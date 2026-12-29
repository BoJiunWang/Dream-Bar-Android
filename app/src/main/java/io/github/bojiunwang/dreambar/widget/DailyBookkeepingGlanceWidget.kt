package io.github.bojiunwang.dreambar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import kotlinx.coroutines.flow.first
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 檔案層級：Widget / 第二種獨立「日常記帳快手」桌面小工具（Jetpack Glance 1.2）
 * 套用模式：Single-Target Adaptive Composition + Per-Widget Preferences State + Pure Theme Resolver
 * 原生 API：Jetpack Glance (`GlanceAppWidget`, `SizeMode.Single`, `GlanceTheme`)、Android `AppWidgetManager`
 *
 * 為什麼這樣設計（Why）：
 * 1. 與「夢想進度儀表板」完全解耦，專注於高頻日常記帳場景：一眼看清今日花費、月預算進度與
 *    每日可用預算、本月收支結餘、帳戶總淨資產與各銀行未繳卡費、分類超支警示與近期明細。
 * 2. 全面整合五大快捷操作：快速記一筆、掃描紙本發票 QR Code、一鍵記轉帳／繳卡費、
 *    AI 讀取信用卡 PDF 帳單，以及免開 App 的「常用消費快捷模板一鍵入帳＋即時復原」。
 * 3. 共用經過驗證的 `DreamWidgetSizeResolver`、`DreamWidgetThemeResolver` 與零閃爍進度條工廠，
 *    確保 2×2／4×2／4×4 縮放零裁切且毫秒級響應 App 深淺色與動態取色設定。
 */
class DailyBookkeepingGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val prefsRepo = PreferencesRepository(appContext)
        val initialDefaultConfig = prefsRepo.loadDefaultBookkeepingWidgetConfig()
        val initialAppPrefs = prefsRepo.preferencesFlow.first()
        val initialSnapshot = BookkeepingWidgetDataProvider.loadSnapshot(appContext)
        val appWidgetId = try {
            GlanceAppWidgetManager(appContext).getAppWidgetId(id)
        } catch (_: Throwable) {
            AppWidgetManager.INVALID_APPWIDGET_ID
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val refreshRevision = prefs[BookkeepingWidgetStateKeys.REFRESH_REVISION] ?: 0L
            val appPrefs by prefsRepo.preferencesFlow.collectAsState(initial = initialAppPrefs)
            val defaultConfig by prefsRepo.defaultBookkeepingWidgetConfigFlow.collectAsState(
                initial = initialDefaultConfig
            )
            val config = BookkeepingWidgetStateKeys.readDisplayConfig(prefs, fallbackDefault = defaultConfig)
            val feedbackBanner = BookkeepingWidgetStateKeys.readFeedbackBanner(prefs)
            val localizedContext = remember(appContext, appPrefs.language) {
                LocaleHelper.wrapContext(appContext, appPrefs.language)
            }

            var skippedInitialReload by remember { mutableStateOf(false) }
            val reloadKey = listOf(
                refreshRevision,
                appPrefs.monthlyDailyBudget,
                appPrefs.categoryBudgets,
                appPrefs.language
            )
            val snapshot by produceState(
                initialValue = initialSnapshot,
                key1 = reloadKey
            ) {
                if (!skippedInitialReload) {
                    skippedInitialReload = true
                    return@produceState
                }
                value = BookkeepingWidgetDataProvider.loadSnapshot(appContext)
            }

            val liveSize = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                try {
                    val options = AppWidgetManager.getInstance(appContext).getAppWidgetOptions(appWidgetId)
                    DreamWidgetSizeResolver.resolveSizeDp(appContext, options)
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            val persistedSize = prefs[BookkeepingWidgetStateKeys.WIDGET_WIDTH_DP]?.let { widthDp ->
                prefs[BookkeepingWidgetStateKeys.WIDGET_HEIGHT_DP]?.let { heightDp ->
                    if (widthDp > 0 && heightDp > 0) DpSize(widthDp.dp, heightDp.dp) else null
                }
            }
            val effectiveSize = liveSize ?: persistedSize ?: LocalSize.current
            val themeSpec = DreamWidgetThemeResolver.resolve(
                context = appContext,
                followAppTheme = config.followAppTheme,
                themeMode = appPrefs.themeMode,
                dynamicColorEnabled = appPrefs.dynamicColorEnabled
            )

            if (themeSpec.colorProviders != null) {
                GlanceTheme(colors = themeSpec.colorProviders) {
                    BookkeepingWidgetRootContent(
                        context = localizedContext,
                        widgetSize = effectiveSize,
                        snapshot = snapshot,
                        config = config,
                        feedbackBanner = feedbackBanner,
                        themeSpec = themeSpec
                    )
                }
            } else {
                GlanceTheme {
                    BookkeepingWidgetRootContent(
                        context = localizedContext,
                        widgetSize = effectiveSize,
                        snapshot = snapshot,
                        config = config,
                        feedbackBanner = feedbackBanner,
                        themeSpec = themeSpec
                    )
                }
            }
        }
    }
}

@Composable
private fun BookkeepingWidgetRootContent(
    context: Context,
    widgetSize: DpSize,
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    feedbackBanner: BookkeepingWidgetFeedbackBanner?,
    themeSpec: DreamWidgetThemeSpec
) {
    val sizeBucket = DreamWidgetSizeResolver.resolveSizeBucket(widgetSize)
    val isWide = sizeBucket != DreamWidgetSizeBucket.COMPACT_2X2
    val isTall = sizeBucket == DreamWidgetSizeBucket.EXPANDED_4X4
    val numFmt = NumberFormat.getNumberInstance(Locale.US)

    val openBookkeepingAction = actionStartActivity(DreamWidgetIntentContract.createDailyExpensesIntent(context))
    val quickAddAction = actionStartActivity(DreamWidgetIntentContract.createQuickAddDailyExpenseIntent(context))
    val scanInvoiceAction = actionStartActivity(DreamWidgetIntentContract.createScanInvoiceIntent(context))
    val quickTransferAction = actionStartActivity(DreamWidgetIntentContract.createQuickTransferIntent(context))
    val importStatementAction = actionStartActivity(DreamWidgetIntentContract.createImportStatementIntent(context))
    val refreshAction = actionRunCallback<RefreshBookkeepingWidgetAction>()

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .padding(horizontal = if (isTall) 14.dp else 11.dp, vertical = if (isTall) 12.dp else 10.dp)
            .clickable(openBookkeepingAction, rippleOverride = R.drawable.bg_widget_no_ripple)
    ) {
        BookkeepingHeaderRow(
            context = context,
            snapshot = snapshot,
            config = config,
            isWide = isWide,
            isTall = isTall,
            onOpenBookkeeping = openBookkeepingAction,
            onQuickAdd = quickAddAction,
            onScanInvoice = scanInvoiceAction,
            onQuickTransfer = quickTransferAction,
            onImportStatement = importStatementAction,
            onRefresh = refreshAction
        )

        Spacer(modifier = GlanceModifier.height(if (isTall) 8.dp else 6.dp))

        when (sizeBucket) {
            DreamWidgetSizeBucket.COMPACT_2X2 -> CompactBookkeepingBody(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt,
                themeSpec = themeSpec,
                onQuickAdd = quickAddAction,
                onScanInvoice = scanInvoiceAction
            )

            DreamWidgetSizeBucket.WIDE_4X2 -> WideBookkeepingBody(
                context = context,
                snapshot = snapshot,
                config = config,
                feedbackBanner = feedbackBanner,
                numFmt = numFmt,
                themeSpec = themeSpec,
                onOpenBookkeeping = openBookkeepingAction,
                onQuickAdd = quickAddAction
            )

            DreamWidgetSizeBucket.EXPANDED_4X4 -> ExpandedBookkeepingBody(
                context = context,
                snapshot = snapshot,
                config = config,
                feedbackBanner = feedbackBanner,
                numFmt = numFmt,
                themeSpec = themeSpec,
                onOpenBookkeeping = openBookkeepingAction,
                onQuickAdd = quickAddAction,
                onScanInvoice = scanInvoiceAction,
                onQuickTransfer = quickTransferAction,
                onImportStatement = importStatementAction
            )
        }
    }
}

@Composable
private fun BookkeepingHeaderRow(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    isWide: Boolean,
    isTall: Boolean,
    onOpenBookkeeping: Action,
    onQuickAdd: Action,
    onScanInvoice: Action,
    onQuickTransfer: Action,
    onImportStatement: Action,
    onRefresh: Action
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .cornerRadius(10.dp)
                .clickable(onOpenBookkeeping, rippleOverride = R.drawable.bg_widget_no_ripple),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_receipt),
                contentDescription = context.getString(R.string.bookkeeping_widget_title),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(18.dp)
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = context.getString(R.string.bookkeeping_widget_title),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = if (isTall) 13.sp else 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (isWide && snapshot.updatedTimeText.isNotBlank()) {
                    Text(
                        text = context.getString(
                            R.string.bookkeeping_widget_header_updated,
                            snapshot.todayCount,
                            snapshot.updatedTimeText
                        ),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 9.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        if (config.showQuickActions) {
            when {
                isTall -> {
                    // 4×4 頂部僅放 Refresh＋Add，其餘 4 項高頻操作改放下方等寬膠囊列，兼顧標題空間與可辨識度
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_refresh,
                        contentDescription = context.getString(R.string.widget_action_refresh),
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        tintColor = GlanceTheme.colors.onSurfaceVariant,
                        buttonSize = 28.dp,
                        iconSize = 14.dp,
                        onClick = onRefresh
                    )
                    Spacer(modifier = GlanceModifier.width(5.dp))
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_add,
                        contentDescription = context.getString(R.string.bookkeeping_widget_action_add),
                        backgroundColor = GlanceTheme.colors.primary,
                        tintColor = GlanceTheme.colors.onPrimary,
                        buttonSize = 28.dp,
                        iconSize = 16.dp,
                        onClick = onQuickAdd
                    )
                }

                isWide -> {
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_qr_scan,
                        contentDescription = context.getString(R.string.bookkeeping_widget_action_scan),
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        tintColor = GlanceTheme.colors.onSecondaryContainer,
                        buttonSize = 26.dp,
                        iconSize = 14.dp,
                        onClick = onScanInvoice
                    )
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_transfer,
                        contentDescription = context.getString(R.string.bookkeeping_widget_action_transfer),
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        tintColor = GlanceTheme.colors.onSecondaryContainer,
                        buttonSize = 26.dp,
                        iconSize = 14.dp,
                        onClick = onQuickTransfer
                    )
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_ai_statement,
                        contentDescription = context.getString(R.string.bookkeeping_widget_action_ai_statement),
                        backgroundColor = GlanceTheme.colors.tertiaryContainer,
                        tintColor = GlanceTheme.colors.onTertiaryContainer,
                        buttonSize = 26.dp,
                        iconSize = 14.dp,
                        onClick = onImportStatement
                    )
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_refresh,
                        contentDescription = context.getString(R.string.widget_action_refresh),
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        tintColor = GlanceTheme.colors.onSurfaceVariant,
                        buttonSize = 26.dp,
                        iconSize = 13.dp,
                        onClick = onRefresh
                    )
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_add,
                        contentDescription = context.getString(R.string.bookkeeping_widget_action_add),
                        backgroundColor = GlanceTheme.colors.primary,
                        tintColor = GlanceTheme.colors.onPrimary,
                        buttonSize = 26.dp,
                        iconSize = 15.dp,
                        onClick = onQuickAdd
                    )
                }

                else -> {
                    BookkeepingIconPill(
                        iconRes = R.drawable.ic_widget_refresh,
                        contentDescription = context.getString(R.string.widget_action_refresh),
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        tintColor = GlanceTheme.colors.onSurfaceVariant,
                        buttonSize = 26.dp,
                        iconSize = 14.dp,
                        onClick = onRefresh
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactBookkeepingBody(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    numFmt: NumberFormat,
    themeSpec: DreamWidgetThemeSpec,
    onQuickAdd: Action,
    onScanInvoice: Action
) {
    val isTodayExceeded = config.showTodayAndBudget && snapshot.budgetStatus == DailyBudgetStatus.EXCEEDED
    val compactCardBg = if (isTodayExceeded) {
        GlanceTheme.colors.errorContainer
    } else {
        GlanceTheme.colors.secondaryContainer
    }
    val compactCardFg = if (isTodayExceeded) {
        GlanceTheme.colors.onErrorContainer
    } else {
        GlanceTheme.colors.onSecondaryContainer
    }

    Column(modifier = GlanceModifier.fillMaxSize()) {
        // 2×2 核心卡片：優先顯示「今日＋本月預算」；若使用者關閉則自動遞補收支結餘或總淨資產
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(compactCardBg)
                .cornerRadius(14.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                config.showTodayAndBudget -> {
                    val todayText = "NT$${numFmt.format(snapshot.todayTotal)}"
                    Text(
                        text = context.getString(R.string.bookkeeping_widget_today_label),
                        style = TextStyle(
                            color = compactCardFg,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = todayText,
                        style = TextStyle(
                            color = compactCardFg,
                            fontSize = adaptiveWidgetAmountSp(todayText, baseSp = 18, minSp = 12).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    val subLine = when {
                        isTodayExceeded && snapshot.overBudgetAmount > 0L -> context.getString(
                            R.string.bookkeeping_widget_budget_over_fmt,
                            numFmt.format(snapshot.overBudgetAmount)
                        )
                        isTodayExceeded -> context.getString(R.string.bookkeeping_widget_budget_reached)
                        snapshot.suggestedDailyAllowance != null -> context.getString(
                            R.string.bookkeeping_widget_month_daily_compact,
                            numFmt.format(snapshot.monthTotal),
                            numFmt.format(snapshot.suggestedDailyAllowance)
                        )
                        else -> context.getString(
                            R.string.bookkeeping_widget_month_only_compact,
                            numFmt.format(snapshot.monthTotal)
                        )
                    }
                    Text(
                        text = subLine,
                        style = TextStyle(
                            color = compactCardFg,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                    if (snapshot.monthlyBudget != null) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        BookkeepingProgressBar(
                            context = context,
                            progress = snapshot.budgetUsageRatio.coerceIn(0f, 1f),
                            onPrimaryContainer = !isTodayExceeded,
                            themeSpec = themeSpec,
                            heightDp = 5.dp
                        )
                    }
                }

                config.showNetAssetsAndCards -> {
                    val netAssetsText = formatSignedCurrency(snapshot.totalNetAssets, numFmt, forcePlus = false)
                    Text(
                        text = context.getString(R.string.bookkeeping_widget_net_assets_label),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = netAssetsText,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = adaptiveWidgetAmountSp(netAssetsText, baseSp = 17, minSp = 11).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = if (snapshot.totalCreditCardDebt == 0L) {
                            context.getString(R.string.bookkeeping_widget_all_cards_clear)
                        } else {
                            context.getString(
                                R.string.bookkeeping_widget_unpaid_cards_fmt,
                                numFmt.format(snapshot.totalCreditCardDebt)
                            )
                        },
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }

                else -> {
                    val netCashflowText = formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true)
                    Text(
                        text = context.getString(R.string.bookkeeping_widget_net_cashflow_label),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = netCashflowText,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = adaptiveWidgetAmountSp(netCashflowText, baseSp = 17, minSp = 11).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = context.getString(
                            R.string.bookkeeping_widget_month_only_compact,
                            numFmt.format(snapshot.monthTotal)
                        ),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        if (config.showQuickActions) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                BookkeepingLabeledActionPill(
                    iconRes = R.drawable.ic_widget_add,
                    label = context.getString(R.string.bookkeeping_widget_action_add_short),
                    backgroundColor = GlanceTheme.colors.primary,
                    contentColor = GlanceTheme.colors.onPrimary,
                    onClick = onQuickAdd,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                BookkeepingLabeledActionPill(
                    iconRes = R.drawable.ic_widget_qr_scan,
                    label = context.getString(R.string.bookkeeping_widget_action_scan_short),
                    backgroundColor = GlanceTheme.colors.primaryContainer,
                    contentColor = GlanceTheme.colors.onPrimaryContainer,
                    onClick = onScanInvoice,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }
    }
}

@Composable
private fun WideBookkeepingBody(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    feedbackBanner: BookkeepingWidgetFeedbackBanner?,
    numFmt: NumberFormat,
    themeSpec: DreamWidgetThemeSpec,
    onOpenBookkeeping: Action,
    onQuickAdd: Action
) {
    val showLeftTile = config.showTodayAndBudget
    val showRightTile = config.showNetAssetsAndCards || config.showCashflowSummary
    val showFeedback = feedbackBanner != null
    val showTemplatesStrip = !showFeedback && config.showQuickTemplates && snapshot.quickTemplates.isNotEmpty()
    val showAlertStrip = !showFeedback && !showTemplatesStrip && config.showCategoryAlerts && snapshot.categoryAlerts.isNotEmpty()
    val showRecentStrip = !showFeedback && !showTemplatesStrip && !showAlertStrip &&
        config.showRecentExpenses && snapshot.recentExpenses.isNotEmpty()

    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (showLeftTile || showRightTile) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
            ) {
                if (showLeftTile) {
                    TodayBudgetTile(
                        context = context,
                        snapshot = snapshot,
                        numFmt = numFmt,
                        themeSpec = themeSpec,
                        compact = true,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                }
                if (showLeftTile && showRightTile) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                }
                if (showRightTile) {
                    AssetsAndCashflowCompactTile(
                        context = context,
                        snapshot = snapshot,
                        showNetAssets = config.showNetAssetsAndCards,
                        showCashflow = config.showCashflowSummary,
                        numFmt = numFmt,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                }
            }
        } else {
            // 若使用者只開了快捷模板／警示／近期消費，友善顯示空態引導或快速新增
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(GlanceTheme.colors.secondaryContainer)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(onQuickAdd, rippleOverride = R.drawable.bg_widget_no_ripple),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = context.getString(
                        R.string.bookkeeping_widget_month_only_compact,
                        numFmt.format(snapshot.monthTotal)
                    ),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }

        if (showFeedback) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            FeedbackUndoStrip(
                context = context,
                banner = feedbackBanner,
                numFmt = numFmt
            )
        } else if (showTemplatesStrip) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            QuickTemplatesRow(
                templates = snapshot.quickTemplates.take(3),
                numFmt = numFmt
            )
        } else if (showAlertStrip) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            CategoryAlertSingleStrip(
                context = context,
                alert = snapshot.categoryAlerts.first(),
                numFmt = numFmt,
                onClick = onOpenBookkeeping
            )
        } else if (showRecentStrip) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            val latest = snapshot.recentExpenses.first()
            RecentExpenseSingleStrip(
                item = latest,
                numFmt = numFmt,
                onClick = onOpenBookkeeping
            )
        }
    }
}

@Composable
private fun ExpandedBookkeepingBody(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    feedbackBanner: BookkeepingWidgetFeedbackBanner?,
    numFmt: NumberFormat,
    themeSpec: DreamWidgetThemeSpec,
    onOpenBookkeeping: Action,
    onQuickAdd: Action,
    onScanInvoice: Action,
    onQuickTransfer: Action,
    onImportStatement: Action
) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        // 4×4 專屬 4 顆等寬圖示＋短標籤快捷膠囊列（避免全塞進 Header 造成標題截斷或圖示難懂）
        if (config.showQuickActions) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                BookkeepingLabeledActionPill(
                    iconRes = R.drawable.ic_widget_add,
                    label = context.getString(R.string.bookkeeping_widget_action_add_short),
                    backgroundColor = GlanceTheme.colors.primary,
                    contentColor = GlanceTheme.colors.onPrimary,
                    onClick = onQuickAdd,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                BookkeepingLabeledActionPill(
                    iconRes = R.drawable.ic_widget_qr_scan,
                    label = context.getString(R.string.bookkeeping_widget_action_scan_short),
                    backgroundColor = GlanceTheme.colors.secondaryContainer,
                    contentColor = GlanceTheme.colors.onSecondaryContainer,
                    onClick = onScanInvoice,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                BookkeepingLabeledActionPill(
                    iconRes = R.drawable.ic_widget_transfer,
                    label = context.getString(R.string.bookkeeping_widget_action_transfer_short),
                    backgroundColor = GlanceTheme.colors.secondaryContainer,
                    contentColor = GlanceTheme.colors.onSecondaryContainer,
                    onClick = onQuickTransfer,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                BookkeepingLabeledActionPill(
                    iconRes = R.drawable.ic_widget_ai_statement,
                    label = context.getString(R.string.bookkeeping_widget_action_ai_short),
                    backgroundColor = GlanceTheme.colors.tertiaryContainer,
                    contentColor = GlanceTheme.colors.onTertiaryContainer,
                    onClick = onImportStatement,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
            Spacer(modifier = GlanceModifier.height(7.dp))
        }

        // 區塊 1：今日花費、本月支出與每日可用預算進度卡
        if (config.showTodayAndBudget) {
            TodayBudgetTile(
                context = context,
                snapshot = snapshot,
                numFmt = numFmt,
                themeSpec = themeSpec,
                compact = false,
                modifier = GlanceModifier.fillMaxWidth()
            )
            Spacer(modifier = GlanceModifier.height(7.dp))
        }

        // 區塊 2：本月收支結餘 × 帳戶總淨資產與各銀行待繳卡費（並排雙卡）
        if (config.showCashflowSummary || config.showNetAssetsAndCards) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                if (config.showCashflowSummary) {
                    CashflowDetailTile(
                        context = context,
                        snapshot = snapshot,
                        numFmt = numFmt,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                if (config.showCashflowSummary && config.showNetAssetsAndCards) {
                    Spacer(modifier = GlanceModifier.width(7.dp))
                }
                if (config.showNetAssetsAndCards) {
                    NetAssetsAndCardsDetailTile(
                        context = context,
                        snapshot = snapshot,
                        numFmt = numFmt,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(7.dp))
        }

        // 區塊 3：一鍵快捷入帳確認／復原橫幅 OR 常用快捷模板膠囊列
        if (feedbackBanner != null) {
            FeedbackUndoStrip(
                context = context,
                banner = feedbackBanner,
                numFmt = numFmt
            )
            Spacer(modifier = GlanceModifier.height(7.dp))
        } else if (config.showQuickTemplates && snapshot.quickTemplates.isNotEmpty()) {
            QuickTemplatesRow(
                templates = snapshot.quickTemplates.take(3),
                numFmt = numFmt
            )
            Spacer(modifier = GlanceModifier.height(7.dp))
        }

        // 區塊 4：超支／接近上限分類警示橫條
        if (config.showCategoryAlerts && snapshot.categoryAlerts.isNotEmpty()) {
            CategoryAlertSingleStrip(
                context = context,
                alert = snapshot.categoryAlerts.first(),
                numFmt = numFmt,
                extraCount = (snapshot.categoryAlerts.size - 1).coerceAtLeast(0),
                onClick = onOpenBookkeeping
            )
            Spacer(modifier = GlanceModifier.height(7.dp))
        }

        // 區塊 5：近期消費明細清單（自動填滿剩餘高度）
        if (config.showRecentExpenses) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(GlanceTheme.colors.surfaceVariant)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .clickable(onOpenBookkeeping, rippleOverride = R.drawable.bg_widget_no_ripple)
            ) {
                Text(
                    text = context.getString(R.string.bookkeeping_widget_recent_title),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                if (snapshot.recentExpenses.isEmpty()) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .clickable(onQuickAdd, rippleOverride = R.drawable.bg_widget_no_ripple),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = context.getString(R.string.bookkeeping_widget_empty_recent),
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )
                    }
                } else {
                    val maxRows = if (config.showCategoryAlerts && snapshot.categoryAlerts.isNotEmpty()) 2 else 3
                    snapshot.recentExpenses.take(maxRows).forEachIndexed { idx, item ->
                        if (idx > 0) Spacer(modifier = GlanceModifier.height(3.dp))
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.dateShort} ${item.title}",
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight()
                            )
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            Text(
                                text = "-$${numFmt.format(item.amount)}",
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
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
private fun TodayBudgetTile(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    numFmt: NumberFormat,
    themeSpec: DreamWidgetThemeSpec,
    compact: Boolean,
    modifier: GlanceModifier
) {
    val isExceeded = snapshot.budgetStatus == DailyBudgetStatus.EXCEEDED
    val containerColor = if (isExceeded) {
        GlanceTheme.colors.errorContainer
    } else {
        GlanceTheme.colors.primaryContainer
    }
    val contentColor = if (isExceeded) {
        GlanceTheme.colors.onErrorContainer
    } else {
        GlanceTheme.colors.onPrimaryContainer
    }

    val todayText = "NT$${numFmt.format(snapshot.todayTotal)}"
    val pctText = snapshot.monthlyBudget?.let { "${(snapshot.budgetUsageRatio * 100f).roundToInt()}%" }

    Column(
        modifier = modifier
            .background(containerColor)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = if (compact) 7.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = context.getString(R.string.bookkeeping_widget_today_label),
                        style = TextStyle(color = contentColor, fontSize = 10.sp),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    if (compact && pctText != null) {
                        Text(
                            text = pctText,
                            style = TextStyle(
                                color = contentColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = todayText,
                    style = TextStyle(
                        color = contentColor,
                        fontSize = adaptiveWidgetAmountSp(
                            todayText,
                            baseSp = if (compact) 16 else 18,
                            minSp = 11
                        ).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            if (!compact) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = context.getString(
                            R.string.bookkeeping_widget_month_only_compact,
                            numFmt.format(snapshot.monthTotal)
                        ),
                        style = TextStyle(
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    val allowanceLine = when {
                        isExceeded && snapshot.overBudgetAmount > 0L -> context.getString(
                            R.string.bookkeeping_widget_budget_over_fmt,
                            numFmt.format(snapshot.overBudgetAmount)
                        )
                        isExceeded -> context.getString(R.string.bookkeeping_widget_budget_reached)
                        snapshot.suggestedDailyAllowance != null -> context.getString(
                            R.string.bookkeeping_widget_daily_allowance_fmt,
                            numFmt.format(snapshot.suggestedDailyAllowance)
                        )
                        else -> context.getString(R.string.bookkeeping_widget_budget_unset)
                    }
                    val expandedSub = if (pctText != null) "$allowanceLine · $pctText" else allowanceLine
                    Text(
                        text = expandedSub,
                        style = TextStyle(color = contentColor, fontSize = 10.sp),
                        maxLines = 1
                    )
                }
            }
        }

        if (compact) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            val compactSub = when {
                isExceeded && snapshot.overBudgetAmount > 0L -> context.getString(
                    R.string.bookkeeping_widget_budget_over_fmt,
                    numFmt.format(snapshot.overBudgetAmount)
                )
                isExceeded -> context.getString(R.string.bookkeeping_widget_budget_reached)
                snapshot.suggestedDailyAllowance != null -> context.getString(
                    R.string.bookkeeping_widget_month_daily_compact,
                    numFmt.format(snapshot.monthTotal),
                    numFmt.format(snapshot.suggestedDailyAllowance)
                )
                else -> context.getString(
                    R.string.bookkeeping_widget_month_only_compact,
                    numFmt.format(snapshot.monthTotal)
                )
            }
            Text(
                text = compactSub,
                style = TextStyle(color = contentColor, fontSize = 10.sp),
                maxLines = 1
            )
        }

        // AndroidRemoteViews 根節點為 match_parent，不可與百分比 Text 並排於水平 Row 以免擠壓文字
        if (snapshot.monthlyBudget != null) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            BookkeepingProgressBar(
                context = context,
                progress = snapshot.budgetUsageRatio.coerceIn(0f, 1f),
                onPrimaryContainer = !isExceeded,
                themeSpec = themeSpec,
                heightDp = 5.dp
            )
        }
    }
}

@Composable
private fun AssetsAndCashflowCompactTile(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    showNetAssets: Boolean,
    showCashflow: Boolean,
    numFmt: NumberFormat,
    modifier: GlanceModifier
) {
    Column(
        modifier = modifier
            .background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showNetAssets) {
            val netAssetsText = formatSignedCurrency(snapshot.totalNetAssets, numFmt, forcePlus = false)
            Text(
                text = context.getString(R.string.bookkeeping_widget_net_assets_label),
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
            Text(
                text = netAssetsText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = adaptiveWidgetAmountSp(netAssetsText, baseSp = 15, minSp = 11).sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            val cardLine = when {
                snapshot.unpaidCreditCards.size == 1 -> {
                    val onlyCard = snapshot.unpaidCreditCards.first()
                    context.getString(
                        R.string.bookkeeping_widget_single_card_fmt,
                        onlyCard.displayName,
                        numFmt.format(snapshot.totalCreditCardDebt)
                    )
                }
                snapshot.unpaidCreditCards.size > 1 -> {
                    val top = snapshot.unpaidCreditCards.first()
                    context.getString(
                        R.string.bookkeeping_widget_top_card_fmt,
                        top.displayName,
                        numFmt.format(snapshot.totalCreditCardDebt)
                    )
                }
                snapshot.totalCreditCardDebt == 0L -> context.getString(R.string.bookkeeping_widget_all_cards_clear)
                else -> context.getString(
                    R.string.bookkeeping_widget_unpaid_cards_fmt,
                    numFmt.format(snapshot.totalCreditCardDebt)
                )
            }
            Text(
                text = cardLine,
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
            if (showCashflow) {
                Text(
                    text = context.getString(
                        R.string.bookkeeping_widget_net_inline_fmt,
                        formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true)
                    ),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = 9.sp
                    ),
                    maxLines = 1
                )
            }
        } else {
            val netCashflowText = formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true)
            Text(
                text = context.getString(R.string.bookkeeping_widget_net_cashflow_label),
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
            Text(
                text = netCashflowText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = adaptiveWidgetAmountSp(netCashflowText, baseSp = 15, minSp = 11).sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = context.getString(
                    R.string.bookkeeping_widget_income_expense_compact,
                    numFmt.format(snapshot.monthIncomeTotal),
                    numFmt.format(snapshot.monthTotal)
                ),
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CashflowDetailTile(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    numFmt: NumberFormat,
    modifier: GlanceModifier
) {
    Column(
        modifier = modifier
            .background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = context.getString(R.string.bookkeeping_widget_net_cashflow_label),
            style = TextStyle(
                color = GlanceTheme.colors.onSecondaryContainer,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        val cashflowText = formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true)
        Text(
            text = cashflowText,
            style = TextStyle(
                color = GlanceTheme.colors.onSecondaryContainer,
                fontSize = adaptiveWidgetAmountSp(cashflowText, baseSp = 14, minSp = 11).sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        Text(
            text = context.getString(
                R.string.bookkeeping_widget_income_line,
                numFmt.format(snapshot.monthIncomeTotal)
            ),
            style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 9.sp),
            maxLines = 1
        )
        Text(
            text = context.getString(
                R.string.bookkeeping_widget_expense_line,
                numFmt.format(snapshot.monthTotal)
            ),
            style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 9.sp),
            maxLines = 1
        )
    }
}

@Composable
private fun NetAssetsAndCardsDetailTile(
    context: Context,
    snapshot: BookkeepingWidgetSnapshot,
    numFmt: NumberFormat,
    modifier: GlanceModifier
) {
    Column(
        modifier = modifier
            .background(GlanceTheme.colors.tertiaryContainer)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = context.getString(R.string.bookkeeping_widget_net_assets_label),
            style = TextStyle(
                color = GlanceTheme.colors.onTertiaryContainer,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        val netAssetsText = formatSignedCurrency(snapshot.totalNetAssets, numFmt, forcePlus = false)
        Text(
            text = netAssetsText,
            style = TextStyle(
                color = GlanceTheme.colors.onTertiaryContainer,
                fontSize = adaptiveWidgetAmountSp(netAssetsText, baseSp = 14, minSp = 11).sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        if (snapshot.unpaidCreditCards.isEmpty()) {
            Text(
                text = context.getString(R.string.bookkeeping_widget_all_cards_clear),
                style = TextStyle(color = GlanceTheme.colors.onTertiaryContainer, fontSize = 9.sp),
                maxLines = 1
            )
        } else {
            snapshot.unpaidCreditCards.take(2).forEach { card ->
                Text(
                    text = "${card.displayName} $${numFmt.format(card.unpaidBalance)}",
                    style = TextStyle(color = GlanceTheme.colors.onTertiaryContainer, fontSize = 9.sp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun QuickTemplatesRow(
    templates: List<DailyQuickTemplate>,
    numFmt: NumberFormat
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        templates.forEachIndexed { idx, tmpl ->
            if (idx > 0) Spacer(modifier = GlanceModifier.width(5.dp))
            val logAction = actionRunCallback<LogQuickTemplateWidgetAction>(
                actionParametersOf(
                    LogQuickTemplateWidgetAction.PARAM_TITLE to tmpl.title,
                    LogQuickTemplateWidgetAction.PARAM_AMOUNT to tmpl.amount,
                    LogQuickTemplateWidgetAction.PARAM_CATEGORY to tmpl.category,
                    LogQuickTemplateWidgetAction.PARAM_SUBCATEGORY to tmpl.subcategory,
                    LogQuickTemplateWidgetAction.PARAM_ACCOUNT_ID to tmpl.accountId,
                    LogQuickTemplateWidgetAction.PARAM_PAYMENT_METHOD to tmpl.paymentMethod.name,
                    LogQuickTemplateWidgetAction.PARAM_BANK_NAME to tmpl.bankName,
                    LogQuickTemplateWidgetAction.PARAM_TAGS_JSON to DailyTagNormalizer.encodeTagsJson(tmpl.tags)
                )
            )
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .background(GlanceTheme.colors.surfaceVariant)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 7.dp, vertical = 5.dp)
                    .clickable(logAction, rippleOverride = R.drawable.bg_widget_no_ripple),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${tmpl.title} $${numFmt.format(tmpl.amount)}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FeedbackUndoStrip(
    context: Context,
    banner: BookkeepingWidgetFeedbackBanner,
    numFmt: NumberFormat
) {
    val undoAction = actionRunCallback<UndoQuickTemplateWidgetAction>(
        actionParametersOf(UndoQuickTemplateWidgetAction.PARAM_EXPENSE_ID to banner.expenseId)
    )
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(GlanceTheme.colors.primary)
            .cornerRadius(12.dp)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = context.getString(
                R.string.bookkeeping_widget_logged_banner,
                banner.title,
                numFmt.format(banner.amount)
            ),
            style = TextStyle(
                color = GlanceTheme.colors.onPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight()
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Row(
            modifier = GlanceModifier
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(10.dp)
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .clickable(undoAction, rippleOverride = R.drawable.bg_widget_no_ripple),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_undo),
                contentDescription = context.getString(R.string.bookkeeping_widget_undo_btn),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                modifier = GlanceModifier.size(12.dp)
            )
            Spacer(modifier = GlanceModifier.width(3.dp))
            Text(
                text = context.getString(R.string.bookkeeping_widget_undo_btn),
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CategoryAlertSingleStrip(
    context: Context,
    alert: BookkeepingWidgetCategoryAlert,
    numFmt: NumberFormat,
    extraCount: Int = 0,
    onClick: Action
) {
    val isExceeded = alert.status == DailyBudgetStatus.EXCEEDED
    val bg = if (isExceeded) GlanceTheme.colors.errorContainer else GlanceTheme.colors.tertiaryContainer
    val fg = if (isExceeded) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onTertiaryContainer
    val pct = (alert.usageRatio * 100f).roundToInt()
    val baseText = if (isExceeded && alert.overAmount > 0L) {
        context.getString(
            R.string.bookkeeping_widget_cat_over_fmt,
            alert.displayLabel,
            pct,
            numFmt.format(alert.overAmount)
        )
    } else {
        context.getString(
            R.string.bookkeeping_widget_cat_warn_fmt,
            alert.displayLabel,
            pct
        )
    }
    val text = if (extraCount > 0) "$baseText +$extraCount" else baseText

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(bg)
            .cornerRadius(12.dp)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .clickable(onClick, rippleOverride = R.drawable.bg_widget_no_ripple),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = TextStyle(
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun RecentExpenseSingleStrip(
    item: BookkeepingWidgetRecentItem,
    numFmt: NumberFormat,
    onClick: Action
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(GlanceTheme.colors.surfaceVariant)
            .cornerRadius(12.dp)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .clickable(onClick, rippleOverride = R.drawable.bg_widget_no_ripple),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${item.dateShort} ${item.title} · ${item.accountOrMethodLabel}",
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 10.sp
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight()
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = "-$${numFmt.format(item.amount)}",
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun BookkeepingProgressBar(
    context: Context,
    progress: Float,
    onPrimaryContainer: Boolean,
    themeSpec: DreamWidgetThemeSpec,
    heightDp: Dp
) {
    val progressRv = DreamWidgetProgressBarFactory.buildRemoteViews(
        context = context,
        progress = progress,
        onPrimaryContainer = onPrimaryContainer,
        themeSpec = themeSpec
    )
    AndroidRemoteViews(
        remoteViews = progressRv,
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(heightDp)
    )
}

@Composable
private fun BookkeepingIconPill(
    iconRes: Int,
    contentDescription: String,
    backgroundColor: ColorProvider,
    tintColor: ColorProvider,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: Action
) {
    Box(
        modifier = GlanceModifier
            .size(buttonSize)
            .background(backgroundColor)
            .cornerRadius(buttonSize / 2)
            .clickable(onClick, rippleOverride = R.drawable.bg_widget_no_ripple),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(tintColor),
            modifier = GlanceModifier.size(iconSize)
        )
    }
}

@Composable
private fun BookkeepingLabeledActionPill(
    iconRes: Int,
    label: String,
    backgroundColor: ColorProvider,
    contentColor: ColorProvider,
    onClick: Action,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(
        modifier = modifier
            .background(backgroundColor)
            .cornerRadius(14.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clickable(onClick, rippleOverride = R.drawable.bg_widget_no_ripple),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = label,
            colorFilter = ColorFilter.tint(contentColor),
            modifier = GlanceModifier.size(13.dp)
        )
        Spacer(modifier = GlanceModifier.width(3.dp))
        Text(
            text = label,
            style = TextStyle(
                color = contentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

internal fun formatSignedCurrency(
    amount: Long,
    numFmt: NumberFormat,
    forcePlus: Boolean
): String {
    val absFormatted = numFmt.format(abs(amount))
    return when {
        amount < 0L -> "-NT$$absFormatted"
        amount > 0L && forcePlus -> "+NT$$absFormatted"
        else -> "NT$$absFormatted"
    }
}

/**
 * 依金額字串長度自適應微調 Glance 字級（比照 `DreamDashboardGlanceWidget`），
 * 避免 7 位數以上金額（如 NT$1,864,000）在 2×2／4×2 小工具右側遭到截斷。
 */
internal fun adaptiveWidgetAmountSp(
    value: String,
    baseSp: Int,
    minSp: Int = 11
): Int = when {
    value.length >= 13 -> (baseSp - 4).coerceAtLeast(minSp)
    value.length >= 10 -> (baseSp - 2).coerceAtLeast(minSp)
    else -> baseSp
}
