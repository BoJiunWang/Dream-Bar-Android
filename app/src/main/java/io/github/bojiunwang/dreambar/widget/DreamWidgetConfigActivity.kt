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
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSectionHeader
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitchRow
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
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
            // 小工具本身跟隨系統 Material You 動態色與深淺模式，設定預覽頁同步採用系統動態色以確保所見即所得
            InstallmentLedgerTheme(
                themeMode = ThemeMode.SYSTEM,
                dynamicColor = true,
                language = savedLanguage
            ) {
                DreamWidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    isTemplateMode = isTemplateMode,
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

private enum class WidgetPreviewSize {
    COMPACT_2X2,
    WIDE_4X2,
    EXPANDED_4X4
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DreamWidgetConfigScreen(
    appWidgetId: Int,
    isTemplateMode: Boolean,
    onBack: () -> Unit,
    onSavedWidget: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var config by remember { mutableStateOf(DreamWidgetDisplayConfig.DEFAULT) }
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
        config = loaded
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
        config = updater(config, newValue).ensureAtLeastOneSectionEnabled()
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
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("widget_config_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.ledger_cancel)
                        )
                    }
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
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            DreamWidgetLivePreviewCard(
                                snapshot = snapshot,
                                config = config,
                                previewSize = previewSize
                            )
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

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
                    }
                }

                // 3. 進階行為與口徑選項
                item(key = "behavior_toggles") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.mortgage_dashboard_toggle),
                            subtitle = stringResource(R.string.widget_toggle_mortgages_desc),
                            checked = config.includeMortgages,
                            onCheckedChange = { config = config.copy(includeMortgages = it) },
                            switchModifier = Modifier.testTag("widget_toggle_mortgages")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.widget_toggle_quick_actions_title),
                            subtitle = stringResource(R.string.widget_toggle_quick_actions_desc),
                            checked = config.showQuickActions,
                            onCheckedChange = { config = config.copy(showQuickActions = it) },
                            switchModifier = Modifier.testTag("widget_toggle_quick_actions")
                        )
                        if (isTemplateMode) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
 * 即時預覽卡片：以與 Glance 小工具相同的 Material You 色彩語意與條件排版邏輯，
 * 讓使用者在 2×2 / 4×2 / 4×4 三種尺寸中預覽實際呈現效果。
 */
@Composable
private fun DreamWidgetLivePreviewCard(
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    previewSize: WidgetPreviewSize
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val widthModifier = when (previewSize) {
        WidgetPreviewSize.COMPACT_2X2 -> Modifier.width(196.dp)
        WidgetPreviewSize.WIDE_4X2 -> Modifier.fillMaxWidth()
        WidgetPreviewSize.EXPANDED_4X4 -> Modifier.fillMaxWidth()
    }
    val isWide = previewSize != WidgetPreviewSize.COMPACT_2X2
    val isTall = previewSize == WidgetPreviewSize.EXPANDED_4X4

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = widthModifier
    ) {
        Column(modifier = Modifier.padding(if (isWide) 14.dp else 12.dp)) {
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

            Spacer(modifier = Modifier.height(10.dp))

            val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
            val showMilestone = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed

            if (showAnyKpi) {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (config.showMonthlyDue) {
                            PreviewKpiTile(
                                label = stringResource(R.string.kpi_monthly_due),
                                value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (config.showRemainingDebt) {
                            PreviewKpiTile(
                                label = stringResource(R.string.kpi_remaining_debt),
                                value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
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
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (config.showRemainingDebt) {
                        PreviewKpiTile(
                            label = stringResource(R.string.kpi_remaining_debt),
                            value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (config.showMonthlyDue && config.showRemainingDebt) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${stringResource(R.string.widget_label_remaining_short)} NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            if (showMilestone) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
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

            val shouldShowBanks = config.showBankSummary &&
                (isTall || !showAnyKpi || (isWide && !showMilestone))
            if (shouldShowBanks) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.widget_upcoming_banks_title),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                val limit = if (isTall) 3 else 2
                snapshot.upcomingBanks.take(limit).forEachIndexed { idx, bank ->
                    if (idx > 0) Spacer(modifier = Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
    }
}

@Composable
private fun PreviewKpiTile(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular().copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    updatedTimeText = "09:00"
)
