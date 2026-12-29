package io.github.bojiunwang.dreambar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSectionHeader
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitchRow
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 檔案層級：Widget / 日常記帳快手桌面小工具原生自訂設定頁（Reconfigurable Activity + 即時預覽）
 * 套用模式：Stateless Composable + Live Preview State Hoisting + M3 Expressive
 * 原生 API：AppWidgetManager.EXTRA_APPWIDGET_ID、enableEdgeToEdge()、Material You Dynamic Color
 *
 * 為什麼這樣設計（Why）：
 * 1. 同時承接「長按記帳小工具 → 編輯（per-appWidgetId）」與「工具與設定 → 日常記帳小工具預設模板與釘選」，
 *    共用同一套 M3 Expressive 設定畫面與 2×2／4×2／4×4 即時預覽，不與原夢想儀表板設定混雜。
 * 2. 內建「至少保留 1 個顯示區塊」防呆提示，確保任何勾選組合皆具實用價值。
 */
class DailyBookkeepingWidgetConfigActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val savedLanguage = LocaleHelper.getSavedLanguage(newBase)
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, savedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val isTemplateMode = intent?.getBooleanExtra(EXTRA_TEMPLATE_MODE, false) == true ||
            appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID

        if (!isTemplateMode) {
            setResult(
                RESULT_CANCELED,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            )
        }

        setContent {
            val savedLanguage = remember { LocaleHelper.getSavedLanguage(this) }
            val prefsRepo = remember { PreferencesRepository(applicationContext) }
            val preferences by prefsRepo.preferencesFlow.collectAsState(
                initial = AppPreferences(language = savedLanguage)
            )
            InstallmentLedgerTheme(
                themeMode = preferences.themeMode,
                dynamicColor = preferences.dynamicColorEnabled,
                latinFont = preferences.latinFont,
                cjkFont = preferences.cjkFont,
                language = preferences.language
            ) {
                DailyBookkeepingWidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    isTemplateMode = isTemplateMode,
                    appPreferences = preferences,
                    onBack = { finish() },
                    onSavedWidget = { savedWidgetId ->
                        setResult(
                            RESULT_OK,
                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, savedWidgetId)
                        )
                        finish()
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_TEMPLATE_MODE = "io.github.bojiunwang.dreambar.EXTRA_BK_WIDGET_TEMPLATE_MODE"

        fun createTemplateModeIntent(context: Context): Intent =
            Intent(context, DailyBookkeepingWidgetConfigActivity::class.java).apply {
                putExtra(EXTRA_TEMPLATE_MODE, true)
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DailyBookkeepingWidgetConfigScreen(
    appWidgetId: Int,
    isTemplateMode: Boolean,
    appPreferences: AppPreferences,
    onBack: () -> Unit,
    onSavedWidget: (Int) -> Unit
) {
    val context = LocalContext.current
    val isInPreview = androidx.compose.ui.platform.LocalInspectionMode.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var config by remember { mutableStateOf(BookkeepingWidgetDisplayConfig.DEFAULT) }
    var hasUserEditedConfig by remember(appWidgetId, isTemplateMode) { mutableStateOf(false) }
    var applyToAllExisting by remember { mutableStateOf(true) }
    var previewSize by remember { mutableStateOf(WidgetPreviewSize.WIDE_4X2) }
    var snapshot by remember { mutableStateOf(sampleBookkeepingPreviewSnapshot(context)) }
    var isSaving by remember { mutableStateOf(false) }

    fun applyUserConfig(next: BookkeepingWidgetDisplayConfig) {
        hasUserEditedConfig = true
        config = next
    }

    LaunchedEffect(appWidgetId, isTemplateMode, isInPreview) {
        if (isInPreview) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            if (isTemplateMode) {
                PreferencesRepository(context).loadDefaultBookkeepingWidgetConfig()
            } else {
                DailyBookkeepingWidgetUpdater.loadConfigForWidget(context, appWidgetId)
            }
        }
        if (!hasUserEditedConfig) {
            config = loaded
        }
    }

    LaunchedEffect(isInPreview) {
        if (isInPreview) return@LaunchedEffect
        val realSnapshot = withContext(Dispatchers.IO) {
            BookkeepingWidgetDataProvider.loadSnapshot(context)
        }
        snapshot = if (realSnapshot.hasAnyRecord) realSnapshot else sampleBookkeepingPreviewSnapshot(context)
    }

    val minOneHint = stringResource(R.string.widget_config_min_one_hint)
    val templateSavedMsg = stringResource(R.string.widget_config_template_saved)
    val pinUnsupportedMsg = stringResource(R.string.widget_pin_unsupported)
    val pinRequestedMsg = stringResource(R.string.widget_pin_requested)

    fun updateContentToggle(
        currentlyEnabled: Boolean,
        newValue: Boolean,
        updater: (BookkeepingWidgetDisplayConfig, Boolean) -> BookkeepingWidgetDisplayConfig
    ) {
        if (currentlyEnabled && !newValue && config.enabledContentSectionCount <= 1) {
            scope.launch { snackbarHostState.showSnackbar(minOneHint) }
            return
        }
        applyUserConfig(updater(config, newValue).ensureAtLeastOneSectionEnabled())
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (isTemplateMode) R.string.bookkeeping_widget_config_template_title
                            else R.string.bookkeeping_widget_config_title
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    ExpressiveIconButton(
                        onClick = onBack,
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.ledger_cancel),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("bk_widget_config_back_button")
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. 2×2 / 4×2 / 4×4 即時預覽區
                item(key = "live_preview") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = stringResource(R.string.widget_config_preview_title),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveConnectedButtonGroup(
                            items = WidgetPreviewSize.entries,
                            selectedItem = previewSize,
                            onItemSelected = { previewSize = it },
                            labelProvider = { size ->
                                when (size) {
                                    WidgetPreviewSize.COMPACT_2X2 -> "2×2"
                                    WidgetPreviewSize.WIDE_4X2 -> "4×2"
                                    WidgetPreviewSize.EXPANDED_4X4 -> "4×4"
                                }
                            },
                            tagProvider = { "bk_widget_preview_${it.name.lowercase()}" },
                            equalWeights = true
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            InstallmentLedgerTheme(
                                themeMode = if (config.followAppTheme) appPreferences.themeMode else ThemeMode.SYSTEM,
                                dynamicColor = if (config.followAppTheme) appPreferences.dynamicColorEnabled else true,
                                latinFont = appPreferences.latinFont,
                                cjkFont = appPreferences.cjkFont,
                                language = appPreferences.language
                            ) {
                                BookkeepingWidgetLivePreviewCard(
                                    snapshot = snapshot,
                                    config = config,
                                    previewSize = previewSize
                                )
                            }
                        }
                    }
                }

                // 2. 顯示內容開關群組
                item(key = "content_toggles") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Dashboard,
                            title = stringResource(R.string.widget_config_sections_title),
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_today_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_today_desc),
                            checked = config.showTodayAndBudget,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showTodayAndBudget, checked) { c, v ->
                                    c.copy(showTodayAndBudget = v)
                                }
                            },
                            switchModifier = Modifier.testTag("bk_widget_toggle_today")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_cashflow_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_cashflow_desc),
                            checked = config.showCashflowSummary,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showCashflowSummary, checked) { c, v ->
                                    c.copy(showCashflowSummary = v)
                                }
                            },
                            switchModifier = Modifier.testTag("bk_widget_toggle_cashflow")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_assets_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_assets_desc),
                            checked = config.showNetAssetsAndCards,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showNetAssetsAndCards, checked) { c, v ->
                                    c.copy(showNetAssetsAndCards = v)
                                }
                            },
                            switchModifier = Modifier.testTag("bk_widget_toggle_assets")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_templates_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_templates_desc),
                            checked = config.showQuickTemplates,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showQuickTemplates, checked) { c, v ->
                                    c.copy(showQuickTemplates = v)
                                }
                            },
                            switchModifier = Modifier.testTag("bk_widget_toggle_templates")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_alerts_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_alerts_desc),
                            checked = config.showCategoryAlerts,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showCategoryAlerts, checked) { c, v ->
                                    c.copy(showCategoryAlerts = v)
                                }
                            },
                            switchModifier = Modifier.testTag("bk_widget_toggle_alerts")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_recent_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_recent_desc),
                            checked = config.showRecentExpenses,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showRecentExpenses, checked) { c, v ->
                                    c.copy(showRecentExpenses = v)
                                }
                            },
                            switchModifier = Modifier.testTag("bk_widget_toggle_recent")
                        )
                    }
                }

                // 3. 外觀與快捷操作設定
                item(key = "behavior_toggles") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Tune,
                            title = stringResource(R.string.widget_config_behavior_title),
                            iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.bookkeeping_widget_toggle_actions_title),
                            subtitle = stringResource(R.string.bookkeeping_widget_toggle_actions_desc),
                            checked = config.showQuickActions,
                            onCheckedChange = { applyUserConfig(config.copy(showQuickActions = it)) },
                            switchModifier = Modifier.testTag("bk_widget_toggle_actions")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.widget_toggle_follow_app_theme_title),
                            subtitle = stringResource(R.string.widget_toggle_follow_app_theme_desc),
                            checked = config.followAppTheme,
                            onCheckedChange = { applyUserConfig(config.copy(followAppTheme = it)) },
                            switchModifier = Modifier.testTag("bk_widget_toggle_follow_theme")
                        )
                        if (isTemplateMode) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.widget_apply_all_existing_title),
                                subtitle = stringResource(R.string.widget_apply_all_existing_desc),
                                checked = applyToAllExisting,
                                onCheckedChange = { applyToAllExisting = it },
                                switchModifier = Modifier.testTag("bk_widget_toggle_apply_all")
                            )
                        }
                    }
                }

                // 4. 儲存與釘選主操作按鈕
                item(key = "actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExpressiveButton(
                            onClick = {
                                if (isSaving) return@ExpressiveButton
                                isSaving = true
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            if (isTemplateMode) {
                                                DailyBookkeepingWidgetUpdater.saveDefaultTemplate(
                                                    context = context,
                                                    config = config,
                                                    applyToAllExisting = applyToAllExisting
                                                )
                                            } else {
                                                DailyBookkeepingWidgetUpdater.saveConfigForWidget(
                                                    context = context,
                                                    appWidgetId = appWidgetId,
                                                    config = config
                                                )
                                            }
                                        }
                                        if (isTemplateMode) {
                                            snackbarHostState.showSnackbar(templateSavedMsg)
                                        } else {
                                            onSavedWidget(appWidgetId)
                                        }
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            },
                            variant = ExpressiveButtonVariant.FILLED,
                            size = ExpressiveButtonSize.SMALL,
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bk_widget_config_save_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (isTemplateMode) R.string.widget_config_save_template_btn
                                    else R.string.widget_config_apply_btn
                                )
                            )
                        }

                        if (isTemplateMode) {
                            ExpressiveButton(
                                onClick = {
                                    if (isSaving) return@ExpressiveButton
                                    isSaving = true
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                DailyBookkeepingWidgetUpdater.saveDefaultTemplate(
                                                    context = context,
                                                    config = config,
                                                    applyToAllExisting = applyToAllExisting
                                                )
                                            }
                                            val pinned = DailyBookkeepingWidgetUpdater.requestPinWidget(context)
                                            snackbarHostState.showSnackbar(
                                                if (pinned) pinRequestedMsg else pinUnsupportedMsg
                                            )
                                        } finally {
                                            isSaving = false
                                        }
                                    }
                                },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                enabled = !isSaving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bk_widget_config_pin_button")
                            ) {
                                Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.widget_pin_to_home_btn))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 412, heightDp = 915)
@Composable
private fun PreviewDailyBookkeepingWidgetConfigZh() {
    InstallmentLedgerTheme(
        themeMode = ThemeMode.LIGHT,
        dynamicColor = false,
        language = AppLanguage.ZH_TW
    ) {
        DailyBookkeepingWidgetConfigScreen(
            appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
            isTemplateMode = true,
            appPreferences = AppPreferences(
                themeMode = ThemeMode.LIGHT,
                dynamicColorEnabled = false,
                language = AppLanguage.ZH_TW
            ),
            onBack = {},
            onSavedWidget = {}
        )
    }
}

@Preview(showBackground = true, locale = "en", widthDp = 412, heightDp = 915)
@Composable
private fun PreviewDailyBookkeepingWidgetConfigEn() {
    InstallmentLedgerTheme(
        themeMode = ThemeMode.LIGHT,
        dynamicColor = false,
        language = AppLanguage.EN
    ) {
        DailyBookkeepingWidgetConfigScreen(
            appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
            isTemplateMode = true,
            appPreferences = AppPreferences(
                themeMode = ThemeMode.LIGHT,
                dynamicColorEnabled = false,
                language = AppLanguage.EN
            ),
            onBack = {},
            onSavedWidget = {}
        )
    }
}
