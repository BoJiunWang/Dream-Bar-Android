package io.github.bojiunwang.dreambar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.DreamSpriteMascot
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
import io.github.bojiunwang.dreambar.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：Widget / 桌面小工具原生自訂設定畫面（Reconfigurable Activity + 即時預覽）
 * 套用模式：MVVM-lite Stateless Composable + Live Preview State Hoisting
 * 原生 API：AppWidgetManager.EXTRA_APPWIDGET_ID、enableEdgeToEdge()、Material You Dynamic Color
 *
 * 為什麼這樣設計（Why）：
 * 1. 同時承接「長按桌面小工具 → 編輯／設定（per-appWidgetId）」與「App 工具箱 → 預設模板與一鍵釘選」，
 *    共用同一套 M3 Expressive 設定與即時預覽介面，零重複實作。
 * 2. 預覽卡以使用者真實帳本快照即時渲染 2×2／4×2／4×4 三種斷點，讓每個勾選切換皆所見即所得。
 */
class DreamWidgetConfigActivity : ComponentActivity() {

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

        // 標準 Android AppWidget 設定規範：使用者中途取消時預設回傳 RESULT_CANCELED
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
            // 設定頁外觀遵循使用者 App 偏好（預設純粹霜白主題，或於設定頁開啟之系統動態色）
            InstallmentLedgerTheme(
                themeMode = preferences.themeMode,
                dynamicColor = preferences.dynamicColorEnabled,
                latinFont = preferences.latinFont,
                cjkFont = preferences.cjkFont,
                language = preferences.language
            ) {
                DreamWidgetConfigScreen(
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
        const val EXTRA_TEMPLATE_MODE = "io.github.bojiunwang.dreambar.EXTRA_WIDGET_TEMPLATE_MODE"

        fun createTemplateModeIntent(context: Context): Intent =
            Intent(context, DreamWidgetConfigActivity::class.java).apply {
                putExtra(EXTRA_TEMPLATE_MODE, true)
            }
    }
}

internal enum class WidgetPreviewSize {
    COMPACT_2X2,
    WIDE_4X2,
    EXPANDED_4X4
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DreamWidgetConfigScreen(
    appWidgetId: Int,
    isTemplateMode: Boolean,
    appPreferences: AppPreferences,
    onBack: () -> Unit,
    onSavedWidget: (Int) -> Unit
) {
    val dreamSpriteEnabled = appPreferences.dreamSpriteEnabled
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var config by remember { mutableStateOf(DreamWidgetDisplayConfig.DEFAULT) }
    // 避免非同步讀取既有模板完成後，覆蓋使用者在載入期間已主動切換的設定（同時消除測試競態）
    var hasUserEditedConfig by remember(appWidgetId, isTemplateMode) { mutableStateOf(false) }

    fun applyUserConfig(next: DreamWidgetDisplayConfig) {
        hasUserEditedConfig = true
        config = next
    }

    var applyToAllExisting by remember { mutableStateOf(true) }
    var previewSize by remember { mutableStateOf(WidgetPreviewSize.WIDE_4X2) }
    var snapshot by remember { mutableStateOf(samplePreviewSnapshot(context)) }
    var isSaving by remember { mutableStateOf(false) }

    // 載入此小工具既有設定（或工具箱預設模板）
    LaunchedEffect(appWidgetId, isTemplateMode) {
        val loaded = withContext(Dispatchers.IO) {
            if (isTemplateMode) {
                PreferencesRepository(context).loadDefaultWidgetConfig()
            } else {
                DreamDashboardWidgetUpdater.loadConfigForWidget(context, appWidgetId)
            }
        }
        if (!hasUserEditedConfig) {
            config = loaded
        }
    }

    // 依是否併入房貸即時載入真實帳本預覽快照（若帳本為空則顯示友善範例數據）
    LaunchedEffect(config.includeMortgages) {
        val realSnapshot = withContext(Dispatchers.IO) {
            DreamWidgetDataProvider.loadSnapshot(context, config)
        }
        snapshot = if (realSnapshot.hasAnyRecord) realSnapshot else samplePreviewSnapshot(context)
    }

    val minOneHint = stringResource(R.string.widget_config_min_one_hint)
    val templateSavedMsg = stringResource(R.string.widget_config_template_saved)
    val pinUnsupportedMsg = stringResource(R.string.widget_pin_unsupported)
    val pinRequestedMsg = stringResource(R.string.widget_pin_requested)

    fun updateContentToggle(
        currentlyEnabled: Boolean,
        newValue: Boolean,
        updater: (DreamWidgetDisplayConfig, Boolean) -> DreamWidgetDisplayConfig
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
                            if (isTemplateMode) R.string.widget_config_template_title
                            else R.string.widget_config_title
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
                        modifier = Modifier.testTag("widget_config_back_button")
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
                // 1. 即時預覽區（可切換 2×2 / 4×2 / 4×4）
                item(key = "live_preview") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Widgets,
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
                            tagProvider = { "widget_preview_${it.name.lowercase()}" },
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
                            // 即時預覽同步反映「跟隨 App 主題設定」開關：開啟套用 App 深淺與動態取色；關閉呈系統 Material You
                            InstallmentLedgerTheme(
                                themeMode = if (config.followAppTheme) appPreferences.themeMode else ThemeMode.SYSTEM,
                                dynamicColor = if (config.followAppTheme) appPreferences.dynamicColorEnabled else true,
                                latinFont = appPreferences.latinFont,
                                cjkFont = appPreferences.cjkFont,
                                language = appPreferences.language
                            ) {
                                DreamWidgetLivePreviewCard(
                                    snapshot = snapshot,
                                    config = config,
                                    previewSize = previewSize,
                                    dreamSpriteEnabled = dreamSpriteEnabled
                                )
                            }
                        }
                    }
                }

                // 2. 可自訂顯示項目開關群組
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
                            title = stringResource(R.string.kpi_monthly_due),
                            subtitle = stringResource(R.string.widget_toggle_monthly_due_desc),
                            checked = config.showMonthlyDue,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showMonthlyDue, checked) { c, v ->
                                    c.copy(showMonthlyDue = v)
                                }
                            },
                            switchModifier = Modifier.testTag("widget_toggle_monthly_due")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.kpi_remaining_debt),
                            subtitle = stringResource(R.string.widget_toggle_remaining_debt_desc),
                            checked = config.showRemainingDebt,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showRemainingDebt, checked) { c, v ->
                                    c.copy(showRemainingDebt = v)
                                }
                            },
                            switchModifier = Modifier.testTag("widget_toggle_remaining_debt")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.kpi_payoff_progress),
                            subtitle = stringResource(R.string.widget_toggle_progress_desc),
                            checked = config.showProgressBar,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showProgressBar, checked) { c, v ->
                                    c.copy(showProgressBar = v)
                                }
                            },
                            switchModifier = Modifier.testTag("widget_toggle_progress")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.kpi_estimated_payoff),
                            subtitle = stringResource(R.string.widget_toggle_payoff_month_desc),
                            checked = config.showEstimatedPayoff,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showEstimatedPayoff, checked) { c, v ->
                                    c.copy(showEstimatedPayoff = v)
                                }
                            },
                            switchModifier = Modifier.testTag("widget_toggle_payoff_month")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.widget_toggle_next_freed_title),
                            subtitle = stringResource(R.string.widget_toggle_next_freed_desc),
                            checked = config.showNextMonthFreed,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showNextMonthFreed, checked) { c, v ->
                                    c.copy(showNextMonthFreed = v)
                                }
                            },
                            switchModifier = Modifier.testTag("widget_toggle_next_freed")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.widget_upcoming_banks_title),
                            subtitle = stringResource(R.string.widget_toggle_banks_desc),
                            checked = config.showBankSummary,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showBankSummary, checked) { c, v ->
                                    c.copy(showBankSummary = v)
                                }
                            },
                            switchModifier = Modifier.testTag("widget_toggle_banks")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.widget_toggle_daily_expenses_title),
                            subtitle = stringResource(R.string.widget_toggle_daily_expenses_desc),
                            checked = config.showDailyExpenses,
                            onCheckedChange = { checked ->
                                updateContentToggle(config.showDailyExpenses, checked) { c, v ->
                                    c.copy(showDailyExpenses = v)
                                }
                            },
                            modifier = Modifier.testTag("widget_toggle_daily_expenses")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        // 築巢進度統計口徑（屬於儀表板顯示內容範圍，不計入至少保留 1 項版面區塊防呆）
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.mortgage_dashboard_toggle),
                            subtitle = stringResource(R.string.widget_toggle_mortgages_desc),
                            checked = config.includeMortgages,
                            onCheckedChange = { applyUserConfig(config.copy(includeMortgages = it)) },
                            switchModifier = Modifier.testTag("widget_toggle_mortgages")
                        )
                    }
                }

                // 3. 外觀與操作設定（頂部快速操作、跟隨 App 主題與同步套用現有小工具）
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
                            title = stringResource(R.string.widget_toggle_quick_actions_title),
                            subtitle = stringResource(R.string.widget_toggle_quick_actions_desc),
                            checked = config.showQuickActions,
                            onCheckedChange = { applyUserConfig(config.copy(showQuickActions = it)) },
                            switchModifier = Modifier.testTag("widget_toggle_quick_actions")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.widget_toggle_follow_app_theme_title),
                            subtitle = stringResource(R.string.widget_toggle_follow_app_theme_desc),
                            checked = config.followAppTheme,
                            onCheckedChange = { applyUserConfig(config.copy(followAppTheme = it)) },
                            modifier = Modifier.testTag("widget_toggle_follow_app_theme")
                        )
                        if (isTemplateMode) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.widget_apply_all_existing_title),
                                subtitle = stringResource(R.string.widget_apply_all_existing_desc),
                                checked = applyToAllExisting,
                                onCheckedChange = { applyToAllExisting = it },
                                switchModifier = Modifier.testTag("widget_toggle_apply_all")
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
                                    withContext(Dispatchers.IO) {
                                        if (isTemplateMode) {
                                            DreamDashboardWidgetUpdater.saveDefaultTemplate(
                                                context = context,
                                                config = config,
                                                applyToAllExisting = applyToAllExisting
                                            )
                                        } else {
                                            DreamDashboardWidgetUpdater.saveConfigForWidget(
                                                context = context,
                                                appWidgetId = appWidgetId,
                                                config = config
                                            )
                                        }
                                    }
                                    isSaving = false
                                    if (isTemplateMode) {
                                        snackbarHostState.showSnackbar(templateSavedMsg)
                                    } else {
                                        onSavedWidget(appWidgetId)
                                    }
                                }
                            },
                            variant = ExpressiveButtonVariant.FILLED,
                            size = ExpressiveButtonSize.SMALL,
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("widget_config_save_button")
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
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            DreamDashboardWidgetUpdater.saveDefaultTemplate(
                                                context = context,
                                                config = config,
                                                applyToAllExisting = applyToAllExisting
                                            )
                                        }
                                        val pinned = DreamDashboardWidgetUpdater.requestPinWidget(context)
                                        snackbarHostState.showSnackbar(
                                            if (pinned) pinRequestedMsg else pinUnsupportedMsg
                                        )
                                    }
                                },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("widget_config_pin_button")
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

/**
 * 即時預覽卡片：以與 Glance 小工具相同的 Material You 色彩語意與自適應空間策略，
 * 讓使用者在 2×2 / 4×2 / 4×4 三種尺寸中預覽實際呈現效果：
 * - 開啟圓夢小精靈且仍有剩餘空間：小精靈會在舞台跑道間自由跑動並做小動作，點擊即時互動！
 * - 關閉圓夢小精靈（或無剩餘空間）：自動延展已啟用區塊填滿整張卡片，不留突兀空白。
 */
@Composable
internal fun DreamWidgetLivePreviewCard(
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    previewSize: WidgetPreviewSize,
    dreamSpriteEnabled: Boolean
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val sizeBucket = when (previewSize) {
        WidgetPreviewSize.COMPACT_2X2 -> DreamWidgetSizeBucket.COMPACT_2X2
        WidgetPreviewSize.WIDE_4X2 -> DreamWidgetSizeBucket.WIDE_4X2
        WidgetPreviewSize.EXPANDED_4X4 -> DreamWidgetSizeBucket.EXPANDED_4X4
    }
    val previewHeightDp = when (previewSize) {
        WidgetPreviewSize.COMPACT_2X2 -> 206f
        WidgetPreviewSize.WIDE_4X2 -> 210f
        WidgetPreviewSize.EXPANDED_4X4 -> 336f
    }
    val showSpritePlayground = DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
        sizeBucket = sizeBucket,
        config = config,
        snapshot = snapshot,
        dreamSpriteEnabled = dreamSpriteEnabled,
        widgetHeightDp = previewHeightDp
    )
    // 預覽高度策略：
    // - 顯示小精靈舞台時（啟用區塊少、空間充裕），採固定高度讓底部跑道舞台透過 weight(1f) 自然展開；
    // - 未顯示小精靈時，採 heightIn(min = ...) 保留真實小工具比例下限且允許隨大字體／完整區塊自然長高，
    //   徹底避免 4×2 預覽在開啟所有資訊列或大字體時壓扁 KPI 卡片導致金額數字垂直裁切。
    val cardSizeModifier = when (previewSize) {
        WidgetPreviewSize.COMPACT_2X2 -> Modifier
            .width(196.dp)
            .let { if (showSpritePlayground) it.height(206.dp) else it.heightIn(min = 196.dp) }
        WidgetPreviewSize.WIDE_4X2 -> Modifier
            .fillMaxWidth()
            .let { if (showSpritePlayground) it.height(210.dp) else it.heightIn(min = 196.dp) }
        WidgetPreviewSize.EXPANDED_4X4 -> Modifier
            .fillMaxWidth()
            .let { if (showSpritePlayground) it.height(336.dp) else it.heightIn(min = 328.dp) }
    }
    val isWide = previewSize != WidgetPreviewSize.COMPACT_2X2
    val isTall = previewSize == WidgetPreviewSize.EXPANDED_4X4

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = cardSizeModifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showSpritePlayground) Modifier.fillMaxHeight() else Modifier)
                .padding(if (isTall) 14.dp else 12.dp)
        ) {
            // 標題列
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_stat_ledger),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.widget_dashboard_title),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isWide) {
                        Text(
                            text = stringResource(
                                R.string.widget_header_active_summary,
                                snapshot.activeCount,
                                snapshot.updatedTimeText
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                if (config.showQuickActions) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
            val showMilestone = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed
            val shouldShowBanks = config.showBankSummary &&
                (isTall || !showAnyKpi || (isWide && !showMilestone))
            // 未開啟小精靈時卡片高度採 heightIn(min) 自然延展（不套用 weight(1f) 硬擠高度），
            // 並於單獨顯示 KPI／進度卡時給予舒適最小高度，確保 2×2／4×2／4×4 絕不裁切任何金額數字
            val fillSpace = !showSpritePlayground
            val soloKpiTile = fillSpace && showAnyKpi && !showMilestone && !shouldShowBanks
            val soloMilestoneCard = fillSpace && showMilestone && !showAnyKpi && !shouldShowBanks

            if (showAnyKpi) {
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (config.showMonthlyDue) {
                            PreviewKpiTile(
                                label = stringResource(R.string.kpi_monthly_due),
                                value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                valueTestTag = "widget_preview_monthly_due_value",
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .then(if (soloKpiTile) Modifier.heightIn(min = 104.dp) else Modifier)
                            )
                        }
                        if (config.showRemainingDebt) {
                            PreviewKpiTile(
                                label = stringResource(R.string.kpi_remaining_debt),
                                value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                valueTestTag = "widget_preview_remaining_debt_value",
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .then(if (soloKpiTile) Modifier.heightIn(min = 104.dp) else Modifier)
                            )
                        }
                    }
                } else {
                    if (config.showMonthlyDue) {
                        PreviewKpiTile(
                            label = stringResource(R.string.kpi_monthly_due),
                            value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            secondaryLine = if (config.showRemainingDebt) {
                                "${stringResource(R.string.widget_label_remaining_short)} NT$${numFmt.format(snapshot.remainingDebtTotal)}"
                            } else {
                                null
                            },
                            valueTestTag = "widget_preview_monthly_due_value",
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (soloKpiTile) Modifier.heightIn(min = 104.dp) else Modifier)
                        )
                    } else if (config.showRemainingDebt) {
                        PreviewKpiTile(
                            label = stringResource(R.string.kpi_remaining_debt),
                            value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            valueTestTag = "widget_preview_remaining_debt_value",
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (soloKpiTile) Modifier.heightIn(min = 104.dp) else Modifier)
                        )
                    }
                }
            }

            if (showMilestone) {
                if (showAnyKpi) Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (soloMilestoneCard) Modifier.heightIn(min = 96.dp) else Modifier)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (config.showProgressBar) {
                            val pct = (snapshot.overallProgress * 100f).roundToInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.widget_progress_label_fmt, pct),
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1
                                )
                                if (config.showEstimatedPayoff && isWide) {
                                    val payoff = snapshot.estimatedPayoffMonth ?: stringResource(R.string.kpi_all_clear)
                                    Text(
                                        text = stringResource(R.string.widget_payoff_compact_fmt, payoff),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { snapshot.overallProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                        if (config.showEstimatedPayoff && (!config.showProgressBar || !isWide)) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val payoff = snapshot.estimatedPayoffMonth ?: stringResource(R.string.kpi_all_clear)
                            Text(
                                text = stringResource(R.string.widget_payoff_compact_fmt, payoff),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                        if (config.showNextMonthFreed) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.kpi_next_month_freed,
                                    "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                                ),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (config.showDailyExpenses) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("widget_preview_daily_strip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val budgetPct = if ((snapshot.dailyMonthlyBudget ?: 0L) > 0L) {
                                (snapshot.dailyBudgetUsageRatio * 100f).roundToInt()
                            } else {
                                null
                            }
                            Text(
                                text = if (budgetPct != null) {
                                    stringResource(R.string.widget_daily_budget_pct_fmt, budgetPct)
                                } else {
                                    stringResource(R.string.widget_daily_strip_label)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "NT$${numFmt.format(snapshot.dailyMonthTotal)}",
                                style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiary
                        ) {
                            Text(
                                text = stringResource(R.string.widget_daily_quick_log_label),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (shouldShowBanks) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.widget_upcoming_banks_title),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(5.dp))
                val limit = if (isTall) {
                    DreamWidgetSpaceCalculator.expandedBankLimit(
                        showAnyKpi = showAnyKpi,
                        showMilestone = showMilestone,
                        fillWithoutSprite = fillSpace
                    )
                } else {
                    2
                }
                val banksToShow = snapshot.upcomingBanks.take(limit)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    banksToShow.forEach { bank ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bank.bankName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isTall) {
                                        Text(
                                            text = bank.paymentDueDay?.let {
                                                stringResource(R.string.widget_bank_due_day_fmt, it)
                                            } ?: stringResource(R.string.widget_bank_due_day_unset),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Text(
                                    text = "NT$${numFmt.format(bank.monthlyDue)}",
                                    style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (showSpritePlayground) {
                Spacer(modifier = Modifier.height(8.dp))
                PreviewSpritePlayground(
                    sizeBucket = sizeBucket,
                    snapshot = snapshot,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

/**
 * 預覽卡中的互動式小精靈舞台：以 M3 Expressive 物理彈簧（Spring）讓小精靈在跑道上自由跑動、
 * 自主換姿勢，點擊時立刻跳往新位置並切換可愛台詞與小動作，所見即所得體驗桌面互動樂趣。
 */
@Composable
private fun PreviewSpritePlayground(
    sizeBucket: DreamWidgetSizeBucket,
    snapshot: DreamWidgetSnapshot,
    modifier: Modifier = Modifier
) {
    var spriteState by remember(sizeBucket) {
        mutableStateOf(
            DreamWidgetSpriteState(
                action = WidgetSpriteAction.STROLL,
                laneIndex = 0,
                facingRight = true
            )
        )
    }

    // 預覽畫面中與真實桌面小工具同步：平時每 950ms 持續沿跑道來回散步（0→1→2→3→4→3→2→1），
    // 若剛被點擊嚇一跳則停留 1.6 秒驚嚇反應後自動恢復悠閒散步！
    LaunchedEffect(sizeBucket, spriteState.pokeCount) {
        if (spriteState.action == WidgetSpriteAction.STARTLED) {
            delay(1_600L)
            spriteState = spriteState.recoverFromStartle()
        }
        val patrolPath = listOf(0, 1, 2, 3, 4, 3, 2, 1)
        val patrolActions = listOf(
            WidgetSpriteAction.STROLL,
            WidgetSpriteAction.STROLL,
            WidgetSpriteAction.PEEK_WAVE,
            WidgetSpriteAction.MAGIC_WAND,
            WidgetSpriteAction.CASTLE_PATROL,
            WidgetSpriteAction.STROLL,
            WidgetSpriteAction.HOP_CHEER,
            WidgetSpriteAction.STROLL
        )
        var stepIdx = patrolPath.indexOf(spriteState.laneIndex).coerceAtLeast(0)
        while (true) {
            delay(950L)
            val prevLane = patrolPath[stepIdx]
            stepIdx = (stepIdx + 1) % patrolPath.size
            val nextLane = patrolPath[stepIdx]
            spriteState = spriteState.copy(
                action = patrolActions[stepIdx],
                laneIndex = nextLane,
                facingRight = nextLane >= prevLane
            )
        }
    }

    val laneFraction by animateFloatAsState(
        targetValue = spriteState.laneIndex.toFloat() / (DreamWidgetSpriteState.LANE_COUNT - 1).toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "preview_sprite_lane"
    )
    val isStartled = spriteState.action == WidgetSpriteAction.STARTLED
    val hopOffsetDp by animateFloatAsState(
        targetValue = when (spriteState.action) {
            WidgetSpriteAction.STARTLED -> -12f
            WidgetSpriteAction.HOP_CHEER -> -6f
            WidgetSpriteAction.NAP_CLOUD -> 2f
            else -> 0f
        },
        animationSpec = spring(
            dampingRatio = if (isStartled) Spring.DampingRatioHighBouncy else Spring.DampingRatioMediumBouncy,
            stiffness = if (isStartled) Spring.StiffnessMedium else Spring.StiffnessMediumLow
        ),
        label = "preview_sprite_hop"
    )
    val tiltDegrees by animateFloatAsState(
        targetValue = when (spriteState.action) {
            WidgetSpriteAction.STARTLED -> if (spriteState.facingRight) -14f else 14f
            WidgetSpriteAction.PEEK_WAVE -> if (spriteState.facingRight) 8f else -8f
            WidgetSpriteAction.STROLL -> if (spriteState.facingRight) 4f else -4f
            WidgetSpriteAction.CASTLE_PATROL -> if (spriteState.facingRight) -3f else 3f
            else -> 0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioHighBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "preview_sprite_tilt"
    )
    val popScale by animateFloatAsState(
        targetValue = if (isStartled) 1.09f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioHighBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "preview_sprite_scale"
    )

    val isCompact = sizeBucket == DreamWidgetSizeBucket.COMPACT_2X2
    val spriteSize = if (isCompact) 36.dp else 44.dp
    val bubbleText = stringResource(spriteState.resolveBubbleRes(snapshot))
    val tapHint = stringResource(R.string.widget_sprite_tap_hint)
    val playgroundCd = stringResource(R.string.widget_sprite_playground_cd)
    val trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag("widget_preview_sprite_playground")
            .semantics { contentDescription = playgroundCd }
            .clickable(role = Role.Button) {
                spriteState = spriteState.nextAfterPoke()
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompact) 8.dp else 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 上排：小精靈動態對話氣泡 + 互動小提示
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = bubbleText,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "preview_sprite_bubble"
                ) { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isCompact) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tapHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
            }

            // 下排：童話星光跑道 + 滑行跳躍的小精靈本體
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.BottomStart
            ) {
                val travelWidth = (maxWidth - spriteSize).coerceAtLeast(0.dp)
                val xOffset = travelWidth * laneFraction

                // 跑道虛線
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .align(Alignment.BottomCenter)
                ) {
                    drawLine(
                        color = trackColor,
                        start = Offset(8.dp.toPx(), size.height * 0.65f),
                        end = Offset(size.width - 8.dp.toPx(), size.height * 0.65f),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                }

                Box(
                    modifier = Modifier
                        .offset(x = xOffset, y = hopOffsetDp.dp)
                        .graphicsLayer {
                            rotationZ = tiltDegrees
                            scaleX = (if (spriteState.facingRight) 1f else -1f) * popScale
                            scaleY = popScale
                        }
                ) {
                    DreamSpriteMascot(
                        mood = spriteState.action.previewMood,
                        size = spriteSize,
                        isStartled = isStartled
                    )
                }

                // 與真實桌面小工具一致的左／中／右三區無波紋點擊判斷：點到立刻在該側嚇一跳，不出現矩形閃爍框，1.6 秒後恢復散步
                Row(modifier = Modifier.fillMaxSize()) {
                    listOf(
                        DreamWidgetSpriteState.ZONE_LEFT,
                        DreamWidgetSpriteState.ZONE_CENTER,
                        DreamWidgetSpriteState.ZONE_RIGHT
                    ).forEach { zone ->
                        val interactionSource = remember(zone) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    spriteState = spriteState.nextAfterStartleTap(zone)
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewKpiTile(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    secondaryLine: String? = null,
    valueTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            // 採用 TextAutoSize.StepBased（不鎖定固定 lineHeight 與 softWrap=false），
            // 在窄版 4×2 預覽與大額 7 位數金額下自動平滑縮放字級，完整顯示不截斷
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular().copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = TextUnit.Unspecified
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 10.sp,
                    maxFontSize = 16.sp,
                    stepSize = 0.5.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (valueTestTag != null) Modifier.testTag(valueTestTag) else Modifier)
            )
            if (secondaryLine != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = secondaryLine,
                    style = MaterialTheme.typography.labelSmall.tabular().copy(
                        lineHeight = TextUnit.Unspecified
                    ),
                    color = contentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 9.sp,
                        maxFontSize = 11.sp,
                        stepSize = 0.5.sp
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun samplePreviewSnapshot(context: Context): DreamWidgetSnapshot = DreamWidgetSnapshot(
    monthlyDueTotal = 12_600L,
    remainingDebtTotal = 68_400L,
    overallProgress = 0.64f,
    estimatedPayoffMonth = "2027-08",
    nextMonthFreedAmount = 3_200L,
    activeCount = 4,
    paidOffCount = 3,
    upcomingBanks = listOf(
        DreamWidgetBankItem(
            bankName = context.getString(R.string.widget_sample_bank_1),
            paymentDueDay = 15,
            monthlyDue = 6_400L,
            remainingTotal = 38_400L,
            activeCount = 2
        ),
        DreamWidgetBankItem(
            bankName = context.getString(R.string.widget_sample_bank_2),
            paymentDueDay = 22,
            monthlyDue = 4_200L,
            remainingTotal = 21_000L,
            activeCount = 1
        ),
        DreamWidgetBankItem(
            bankName = context.getString(R.string.widget_sample_bank_3),
            paymentDueDay = 27,
            monthlyDue = 2_000L,
            remainingTotal = 9_000L,
            activeCount = 1
        )
    ),
    hasAnyRecord = true,
    isAllPaidOff = false,
    dailyMonthTotal = 6_850L,
    dailyMonthlyBudget = 15_000L,
    dailyBudgetUsageRatio = 6_850f / 15_000f,
    dailyExpenseCount = 14,
    updatedTimeText = "09:00"
)
