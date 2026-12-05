package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.domain.engine.ExportImportCodec
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppPreferences
import com.example.domain.model.BankSetting
import com.example.domain.model.InstallmentItem
import com.example.domain.model.ThemeMode
import com.example.system.NotificationHelper
import com.example.system.ShareCardRenderer
import com.example.ui.viewmodel.LedgerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 檔案層級：UI / 匯出、繳款提醒、Google 帳號同步與外觀雙語設定畫面（ToolsSettingsScreen）
 * 套用模式：Stateless Settings & Tools Screen
 * 原生 API：ActivityResultContracts.RequestPermission (POST_NOTIFICATIONS)、
 *          ClipboardManager、WorkManager 排程觸發、SAF JSON 還原、FileProvider ShareSheet
 *
 * 為什麼這樣設計（Why）：
 * 將帳號雲端同步、淺/深/系統三段主題、繁中/英文即時雙語切換、每日 09:00 本機通知排程、
 * .ics 行事曆匯出，以及 Google Sheets TSV（含公式切換）/ CSV / JSON 備份還原與多列貼上整合於清晰卡片中。
 */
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
    onLanguageChange: (AppLanguage) -> Unit,
    onGlobalReminderToggle: (Boolean) -> Unit,
    onManageBanksClick: () -> Unit,
    onImportInstallments: (List<InstallmentItem>) -> Unit,
    onImportBanks: (List<BankSetting>) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var includeSheetsFormulas by remember { mutableStateOf(true) }
    var pasteInput by remember { mutableStateOf("") }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.auth_section_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        if (userEmail != null) {
                            Text(
                                text = "${userName ?: "Google User"} ($userEmail)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.guestPendingMigrationCount > 0) {
                                Button(
                                    onClick = onMigrateGuestClick,
                                    enabled = !uiState.isMigrating,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(
                                            R.string.auth_migrate_banner_title,
                                            uiState.guestPendingMigrationCount
                                        )
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onSignOutClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.auth_sign_out))
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.auth_guest_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onGoogleSignInClick,
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(stringResource(R.string.auth_sign_in_google))
                                }
                            }
                        }
                    }
                }
            }

            // 2. 外觀主題與繁英雙語切換
            item(key = "appearance_card") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.section_appearance),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                val labelRes = when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                }
                                FilterChip(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    label = { Text(stringResource(labelRes)) },
                                    modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                                )
                            }
                        }

                        HorizontalDivider()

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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = preferences.language == AppLanguage.ZH_TW,
                                onClick = {
                                    if (preferences.language != AppLanguage.ZH_TW) {
                                        onLanguageChange(AppLanguage.ZH_TW)
                                    }
                                },
                                label = { Text(stringResource(R.string.lang_zh_tw)) },
                                modifier = Modifier.testTag("lang_zh_tw_chip")
                            )
                            FilterChip(
                                selected = preferences.language == AppLanguage.EN,
                                onClick = {
                                    if (preferences.language != AppLanguage.EN) {
                                        onLanguageChange(AppLanguage.EN)
                                    }
                                },
                                label = { Text(stringResource(R.string.lang_en)) },
                                modifier = Modifier.testTag("lang_en_chip")
                            )
                        }
                    }
                }
            }

            // 3. 繳款提醒（WorkManager 09:00）與 .ics 行事曆匯出
            item(key = "reminders_card") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.section_reminders),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.reminder_global_switch),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = stringResource(R.string.reminder_global_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.globalReminderEnabled,
                                onCheckedChange = onGlobalReminderToggle,
                                modifier = Modifier.testTag("global_reminder_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.reminder_permission_grant))
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        val sent = NotificationHelper.sendTestNotification(context)
                                        if (sent) {
                                            onShowMessage(context.getString(R.string.reminder_test_sent))
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("send_test_notif_btn")
                                ) {
                                    Text(stringResource(R.string.reminder_test_btn))
                                }
                            }
                            OutlinedButton(
                                onClick = onManageBanksClick,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.bank_summary_manage))
                            }
                        }

                        OutlinedButton(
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_ics_btn")
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.reminder_export_ics))
                        }
                    }
                }
            }

            // 4. Google Sheets TSV/公式、CSV、JSON 備份還原與多列貼上批次匯入
            item(key = "export_card") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.TableChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.section_export),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.export_formula_toggle),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = includeSheetsFormulas,
                                onCheckedChange = { includeSheetsFormulas = it }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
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
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_tsv_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.export_copy_tsv))
                            }
                            OutlinedButton(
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
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_csv_btn")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.export_csv))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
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
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.export_json))
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        jsonImportLauncher.launch(arrayOf("application/json", "text/plain"))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.import_json))
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text(
                            text = stringResource(R.string.import_paste_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        OutlinedTextField(
                            value = pasteInput,
                            onValueChange = { pasteInput = it },
                            placeholder = { Text(stringResource(R.string.import_paste_hint)) },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("batch_paste_input")
                        )
                        Button(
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("batch_paste_import_btn")
                        ) {
                            Text(stringResource(R.string.import_paste_btn))
                        }
                    }
                }
            }

            // 5. 版本號頁尾
            item(key = "version_footer") {
                Text(
                    text = stringResource(R.string.app_version_footer, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}
