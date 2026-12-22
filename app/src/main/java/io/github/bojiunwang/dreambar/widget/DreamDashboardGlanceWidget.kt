package io.github.bojiunwang.dreambar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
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
import androidx.glance.color.ColorProviders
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
import androidx.glance.material3.ColorProviders
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.DarkColors
import io.github.bojiunwang.dreambar.ui.theme.LightColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：Widget / 夢想儀表板 Material You 自適應桌面小工具（Jetpack Glance 1.2）
 * 套用模式：Single-Target Adaptive Composition + Zero-Flicker Partial Update Support + Per-Widget Preferences State
 * 原生 API：Jetpack Glance (`GlanceAppWidget`, `SizeMode.Single`, `GlanceTheme`)、Android `AppWidgetManager.getAppWidgetOptions`
 *
 * 為什麼這樣設計（Why）：
 * 1. 採用 `SizeMode.Single` 搭配即時解析 `AppWidgetManager.getAppWidgetOptions()`（及 `onAppWidgetOptionsChanged` 縮放更新）：
 *    Android `AppWidgetManager.partiallyUpdateAppWidget()` 在 `SizeMode.Responsive`（多尺寸 `Map<SizeF, RemoteViews>`）
 *    下會靜默失效；改為 `SizeMode.Single` 產出單一具體 `RemoteViews` 後，既能完整支援 2×2／4×2／4×4 自適應排版，
 *    又能解鎖原生零閃爍局部更新，且只需傳輸當前 1 個尺寸的點陣圖，將 4×4 小精靈畫質提升至 160px！
 * 2. 全面透過 `GlanceTheme`（不寫死色碼）自動承接 Android Material You 系統動態桌布配色與深淺模式。
 * 3. 在 `provideGlance` 階段於 IO 執行緒讀取初始快照後，於 `provideContent` 透過 `collectAsState` 與 `produceState`
 *    持續觀察 DataStore 偏好（深淺主題、動態取色、小精靈開關、語言、預設模板）與 `REFRESH_REVISION`：
 *    Jetpack Glance 在 Active `AppWidgetSession`（約 45 秒）內呼叫 `update()` 只會重組 `provideContent` 而不會重啟 `provideGlance`，
 *    透過組合內響應式訂閱，可確保「跟隨 App 主題設定」與動態配色切換毫秒級立即生效。
 */
class DreamDashboardGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val prefsRepo = PreferencesRepository(appContext)
        val initialDefaultConfig = prefsRepo.loadDefaultWidgetConfig()
        val initialAppPrefs = prefsRepo.preferencesFlow.first()
        val initialLocalizedContext = LocaleHelper.wrapContext(appContext, initialAppPrefs.language)
        val initialOtherCharityBankLabel = initialLocalizedContext.getString(R.string.charity_title)
        val appWidgetId = try {
            GlanceAppWidgetManager(appContext).getAppWidgetId(id)
        } catch (_: Throwable) {
            AppWidgetManager.INVALID_APPWIDGET_ID
        }

        // 首次進入先於 IO 讀取完整 Room 資料作為首幀初始值，避免 provideContent 首幀閃爍或空白
        val initialRawData = loadRawLedgerData(
            appContext = appContext,
            includeDonations = initialAppPrefs.includeDonationsInDashboard,
            includeDailyExpenses = initialAppPrefs.includeDailyExpensesInDashboard,
            monthlyDailyBudget = initialAppPrefs.monthlyDailyBudget,
            otherCharityBankLabel = initialOtherCharityBankLabel
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val refreshRevision = prefs[DreamWidgetStateKeys.REFRESH_REVISION] ?: 0L
            // 在 provideContent 內收集 DataStore Flow，確保 Active Session 期間切換動態配色／主題／小精靈立即重組
            val appPrefs by prefsRepo.preferencesFlow.collectAsState(initial = initialAppPrefs)
            val defaultConfig by prefsRepo.defaultWidgetConfigFlow.collectAsState(initial = initialDefaultConfig)
            val config = DreamWidgetStateKeys.readDisplayConfig(prefs, fallbackDefault = defaultConfig)
            val spriteState = DreamWidgetStateKeys.readSpriteState(prefs)
            val localizedContext = remember(appContext, appPrefs.language) {
                LocaleHelper.wrapContext(appContext, appPrefs.language)
            }
            val otherCharityBankLabel = remember(localizedContext) {
                localizedContext.getString(R.string.charity_title)
            }
            // 當 REFRESH_REVISION 推進或愛心／日常記帳計入設定／預算／語系變動時重新載入本地 Room 資料，跳過首幀重複查詢
            var skippedInitialReload by remember { mutableStateOf(false) }
            val reloadKey = listOf(
                refreshRevision,
                appPrefs.includeDonationsInDashboard,
                appPrefs.includeDailyExpensesInDashboard,
                appPrefs.monthlyDailyBudget,
                otherCharityBankLabel
            )
            val rawData by produceState(
                initialValue = initialRawData,
                key1 = reloadKey
            ) {
                if (!skippedInitialReload) {
                    skippedInitialReload = true
                    return@produceState
                }
                value = loadRawLedgerData(
                    appContext = appContext,
                    includeDonations = appPrefs.includeDonationsInDashboard,
                    includeDailyExpenses = appPrefs.includeDailyExpensesInDashboard,
                    monthlyDailyBudget = appPrefs.monthlyDailyBudget,
                    otherCharityBankLabel = otherCharityBankLabel
                )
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
            val persistedSize = prefs[DreamWidgetStateKeys.WIDGET_WIDTH_DP]?.let { widthDp ->
                prefs[DreamWidgetStateKeys.WIDGET_HEIGHT_DP]?.let { heightDp ->
                    if (widthDp > 0 && heightDp > 0) DpSize(widthDp.dp, heightDp.dp) else null
                }
            }
            val effectiveSize = liveSize ?: persistedSize ?: LocalSize.current
            val snapshot = DreamWidgetDataProvider.buildSnapshot(
                installments = rawData.installments,
                bankSettings = rawData.bankSettings,
                mortgages = rawData.mortgages,
                includeMortgages = config.includeMortgages,
                charityDonations = rawData.charityDonations,
                includeDonations = rawData.includeDonations,
                dailyExpenses = rawData.dailyExpenses,
                includeDailyExpenses = rawData.includeDailyExpenses,
                monthlyDailyBudget = rawData.monthlyDailyBudget,
                otherCharityBankLabel = rawData.otherCharityBankLabel,
                referenceDate = rawData.referenceDate,
                updatedTimeText = rawData.updatedTimeText
            )

            val themeSpec = DreamWidgetThemeResolver.resolve(
                context = appContext,
                followAppTheme = config.followAppTheme,
                themeMode = appPrefs.themeMode,
                dynamicColorEnabled = appPrefs.dynamicColorEnabled
            )

            // 依每張小工具的 followAppTheme 決定採用 App 主題色盤（純粹霜白／鎖定深淺／App 動態色）或跟隨系統 Material You
            if (themeSpec.colorProviders != null) {
                GlanceTheme(colors = themeSpec.colorProviders) {
                    DreamDashboardWidgetContent(
                        context = localizedContext,
                        widgetSize = effectiveSize,
                        snapshot = snapshot,
                        config = config,
                        dreamSpriteEnabled = appPrefs.dreamSpriteEnabled,
                        spriteState = spriteState,
                        themeSpec = themeSpec
                    )
                }
            } else {
                GlanceTheme {
                    DreamDashboardWidgetContent(
                        context = localizedContext,
                        widgetSize = effectiveSize,
                        snapshot = snapshot,
                        config = config,
                        dreamSpriteEnabled = appPrefs.dreamSpriteEnabled,
                        spriteState = spriteState,
                        themeSpec = themeSpec
                    )
                }
            }
        }
    }

    /**
     * 於 IO 執行緒讀取當前帳號（或訪客）的 Room 帳本資料快照，供首次進入與 `REFRESH_REVISION` 推進時使用。
     */
    private suspend fun loadRawLedgerData(
        appContext: Context,
        includeDonations: Boolean,
        includeDailyExpenses: Boolean,
        monthlyDailyBudget: Long?,
        otherCharityBankLabel: String
    ): WidgetRawLedgerData = withContext(Dispatchers.IO) {
        FirebaseStartupGuard.ensureFirebaseInitialized(appContext)
        val ownerScope = FirebaseStartupGuard.safeFirebaseAuth()?.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: LedgerDatabase.GUEST_SCOPE
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        WidgetRawLedgerData(
            installments = dao.getInstallmentsOnce(ownerScope).map { it.toDomain() },
            bankSettings = dao.getBankSettingsOnce(ownerScope).map { it.toDomain() },
            mortgages = dao.getMortgagesOnce(ownerScope).map { it.toDomain() },
            charityDonations = if (includeDonations) {
                dao.getCharityDonationsOnce(ownerScope).map { it.toDomain() }
            } else {
                emptyList()
            },
            dailyExpenses = dao.getDailyExpensesOnce(ownerScope).map { it.toDomain() },
            includeDonations = includeDonations,
            includeDailyExpenses = includeDailyExpenses,
            monthlyDailyBudget = monthlyDailyBudget,
            otherCharityBankLabel = otherCharityBankLabel,
            referenceDate = LocalDate.now(),
            updatedTimeText = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
        )
    }

    companion object {
        val COMPACT_SIZE = DpSize(130.dp, 130.dp)
        val WIDE_SIZE = DpSize(250.dp, 130.dp)
        val EXPANDED_SIZE = DpSize(250.dp, 250.dp)
    }
}

/**
 * 解析桌面小工具即時尺寸（dp）：
 * 優先讀取 Android 12+ `OPTION_APPWIDGET_SIZES` 精確尺寸清單，並依螢幕方向退回 `MIN_WIDTH`／`MAX_HEIGHT`，
 * 讓 `SizeMode.Single` 在 2×2／4×2／4×4 自由縮放時能精準判斷斷點。
 */
internal object DreamWidgetSizeResolver {

    const val WIDE_MIN_WIDTH_DP = 230f
    // 與 DreamDashboardGlanceWidget.EXPANDED_SIZE (250dp × 250dp) 對齊：
    // 實機 4×5 桌面的 4×2 小工具高度常落在 220–245dp，若維持 220dp 門檻會誤判為 ExpandedDashboardBody，
    // 導致 3 行進度卡被壓扁成只剩一條細長進度條。
    const val EXPANDED_MIN_HEIGHT_DP = 250f

    /**
     * 依小工具實際 dp 尺寸判斷對應版型分類（`COMPACT_2X2`／`WIDE_4X2`／`EXPANDED_4X4`）。
     */
    fun resolveSizeBucket(size: DpSize): DreamWidgetSizeBucket = when {
        size.height.value >= EXPANDED_MIN_HEIGHT_DP -> DreamWidgetSizeBucket.EXPANDED_4X4
        size.width.value >= WIDE_MIN_WIDTH_DP -> DreamWidgetSizeBucket.WIDE_4X2
        else -> DreamWidgetSizeBucket.COMPACT_2X2
    }

    fun resolveSizeDp(context: Context, options: Bundle?): DpSize? {
        if (options == null) return null
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val sizes = options.getParcelableArrayList(
            AppWidgetManager.OPTION_APPWIDGET_SIZES,
            SizeF::class.java
        )
        if (!sizes.isNullOrEmpty()) {
            val picked = when {
                sizes.size == 1 -> sizes[0]
                isLandscape -> sizes.maxBy { it.width }
                else -> sizes.maxBy { it.height }
            }
            if (picked.width > 0f && picked.height > 0f) {
                return DpSize(picked.width.dp, picked.height.dp)
            }
        }
        val widthDp = if (isLandscape) {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        } else {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        }
        val heightDp = if (isLandscape) {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        } else {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        }
        if (widthDp > 0 && heightDp > 0) {
            return DpSize(widthDp.dp, heightDp.dp)
        }
        return null
    }
}

/**
 * 桌面小工具主題色彩解析規格：
 * 為什麼需要獨立解析器：
 * 1. 當使用者關閉 `followAppTheme` 時，維持原生 `GlanceTheme`（不帶自訂 colors）與系統動態色 XML 資源，
 *    讓桌面小工具自然融入系統桌布 Material You 與系統深淺模式。
 * 2. 當使用者開啟 `followAppTheme` 時，同步承接 App 的 `themeMode`（跟隨系統／淺色／深色）與
 *    `dynamicColorEnabled`（純粹霜白主題 vs 系統動態取色），並為 `AndroidRemoteViews`（零閃爍進度條、
 *    小精靈氣泡與星光跑道）產出原生 API 31+ `(notNight, night)` 雙色對，即使系統切換深淺模式也能即時同步。
 */
internal data class DreamWidgetThemeSpec(
    val useCustomColors: Boolean,
    val colorProviders: ColorProviders?,
    val progressTrackLightOnPrimary: Int = 0,
    val progressTrackDarkOnPrimary: Int = 0,
    val progressTrackLightOnSurface: Int = 0,
    val progressTrackDarkOnSurface: Int = 0,
    val progressFillLight: Int = 0,
    val progressFillDark: Int = 0,
    val spriteTextLight: Int = 0,
    val spriteTextDark: Int = 0,
    val spriteTrackLight: Int = 0,
    val spriteTrackDark: Int = 0,
    val activePrimary: Int = 0,
    val activePrimaryContainer: Int = 0,
    val activeTertiary: Int = 0
) {
    companion object {
        val SYSTEM_DEFAULT = DreamWidgetThemeSpec(
            useCustomColors = false,
            colorProviders = null
        )
    }
}

internal object DreamWidgetThemeResolver {

    fun resolve(
        context: Context,
        followAppTheme: Boolean,
        themeMode: ThemeMode,
        dynamicColorEnabled: Boolean
    ): DreamWidgetThemeSpec {
        if (!followAppTheme) return DreamWidgetThemeSpec.SYSTEM_DEFAULT

        val lightBase = if (dynamicColorEnabled) dynamicLightColorScheme(context) else LightColors
        val darkBase = if (dynamicColorEnabled) dynamicDarkColorScheme(context) else DarkColors

        // 鎖定淺色時 day/night 皆取 lightBase；鎖定深色時皆取 darkBase；跟隨系統時各取其色讓桌面原生切換
        val effectiveLight = if (themeMode == ThemeMode.DARK) darkBase else lightBase
        val effectiveDark = if (themeMode == ThemeMode.LIGHT) lightBase else darkBase

        val isSystemNightNow =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val activeScheme = if (isSystemNightNow) effectiveDark else effectiveLight

        return DreamWidgetThemeSpec(
            useCustomColors = true,
            colorProviders = ColorProviders(
                light = effectiveLight,
                dark = effectiveDark
            ),
            progressTrackLightOnPrimary = effectiveLight.surface.toArgb(),
            progressTrackDarkOnPrimary = effectiveDark.surface.toArgb(),
            progressTrackLightOnSurface = effectiveLight.surfaceVariant.toArgb(),
            progressTrackDarkOnSurface = effectiveDark.surfaceVariant.toArgb(),
            progressFillLight = effectiveLight.primary.toArgb(),
            progressFillDark = effectiveDark.primary.toArgb(),
            spriteTextLight = effectiveLight.primary.toArgb(),
            spriteTextDark = effectiveDark.primary.toArgb(),
            spriteTrackLight = effectiveLight.primary.copy(alpha = 0.35f).toArgb(),
            spriteTrackDark = effectiveDark.primary.copy(alpha = 0.42f).toArgb(),
            activePrimary = activeScheme.primary.toArgb(),
            activePrimaryContainer = activeScheme.primaryContainer.toArgb(),
            activeTertiary = activeScheme.tertiary.toArgb()
        )
    }
}

/**
 * 桌面小工具「零閃爍」進度條工廠（ImageView + ClipDrawable + setImageLevel）：
 * 為什麼不用 Glance `LinearProgressIndicator`（Android 原生 `ProgressBar`）：
 * 當使用者點擊小精靈觸發 `AppWidgetManager.partiallyUpdateAppWidget()` 時，系統桌面會重套（reapply）
 * 小工具的 `RemoteViews`；原生 `ProgressBar` 每次 reapply 都會重跑 `setIndeterminate(false)` 與
 * `setProgressTintList()` 導致進度條短暫閃爍。改用靜態綁定 `<clip>` Drawable 的 `ImageView`，
 * 在相同進度下 `setImageLevel(level)` 為 100% 零重繪 NO-OP，並於「跟隨 App 主題」時透過 API 31+
 * `setColorInt("setColorFilter", light, dark)` 同步套用 App 主題色彩，兼顧零閃爍與高對比主題一致性。
 */
internal object DreamWidgetProgressBarFactory {
    const val MAX_DRAWABLE_LEVEL = 10_000

    fun toDrawableLevel(progress: Float): Int =
        (progress.coerceIn(0f, 1f) * MAX_DRAWABLE_LEVEL).roundToInt()

    fun buildRemoteViews(
        context: Context,
        progress: Float,
        onPrimaryContainer: Boolean,
        themeSpec: DreamWidgetThemeSpec = DreamWidgetThemeSpec.SYSTEM_DEFAULT
    ): RemoteViews {
        val level = toDrawableLevel(progress)
        if (themeSpec.useCustomColors) {
            val trackLight = if (onPrimaryContainer) {
                themeSpec.progressTrackLightOnPrimary
            } else {
                themeSpec.progressTrackLightOnSurface
            }
            val trackDark = if (onPrimaryContainer) {
                themeSpec.progressTrackDarkOnPrimary
            } else {
                themeSpec.progressTrackDarkOnSurface
            }
            return RemoteViews(context.packageName, R.layout.widget_progress_bar_themed).apply {
                setColorInt(R.id.widget_progress_track_themed, "setColorFilter", trackLight, trackDark)
                setColorInt(
                    R.id.widget_progress_fill_themed,
                    "setColorFilter",
                    themeSpec.progressFillLight,
                    themeSpec.progressFillDark
                )
                setInt(R.id.widget_progress_fill_themed, "setImageLevel", level)
            }
        }
        val layoutRes = if (onPrimaryContainer) {
            R.layout.widget_progress_bar_primary_container
        } else {
            R.layout.widget_progress_bar_surface
        }
        val viewId = if (onPrimaryContainer) {
            R.id.widget_progress_image_primary
        } else {
            R.id.widget_progress_image_surface
        }
        return RemoteViews(context.packageName, layoutRes).apply {
            setInt(viewId, "setImageLevel", level)
        }
    }
}

/**
 * 展開版（4×3／4×4）小工具的 KPI 與進度卡高度權重規格計算器：
 * 為什麼需要獨立規格：
 * 過去在 220–269dp 高度且關閉銀行清單與小精靈時，KPI 列與 3 行進度卡同時套用 `defaultWeight()`
 * 強制 50/50 對半切分，且進度卡被套用加大內距／大間距，導致進度條下方的「下月多出自由預算」文字底部被裁切。
 * 此規格在緊湊展開高度（< 270dp）下讓 KPI 維持自然高度、把剩餘空間優先讓給 3 行進度卡，並僅在進度卡單獨顯示時
 * 才放大為 Hero 字級與大間距，確保任何高度下文字皆完整顯示不截斷。
 */
internal data class DreamWidgetMilestoneLayoutSpec(
    val expandKpiToFill: Boolean,
    val expandMilestoneToFill: Boolean,
    val expandBanksToFill: Boolean,
    val useHeroMilestoneStyle: Boolean,
    val compactDense: Boolean,
    val sectionGapDp: Int,
    val milestoneVerticalPaddingDp: Int,
    val milestoneInnerGapDp: Int,
    val progressBarHeightDp: Int,
    val progressTitleSp: Int,
    val progressSubtextSp: Int,
    val kpiVerticalPaddingDp: Int,
    val kpiLabelSp: Int,
    val kpiGapDp: Int,
    val kpiValueSp: Int,
    val dailyVerticalPaddingDp: Int,
    val dailyValueSp: Int
) {
    companion object {
        private const val TALL_BALANCED_HEIGHT_DP = 270f
        private const val DENSE_EXPANDED_COMFORTABLE_HEIGHT_DP = 285f
        private const val DENSE_EXPANDED_MIN_EXPAND_HEIGHT_DP = 245f

        fun resolve(
            widgetHeightDp: Float,
            showAnyKpi: Boolean,
            showMilestone: Boolean,
            showBankSummary: Boolean,
            shownBanksCount: Int,
            fillWithoutSprite: Boolean,
            showDailyExpenses: Boolean = false
        ): DreamWidgetMilestoneLayoutSpec {
            val isTallBalanced = widgetHeightDp >= TALL_BALANCED_HEIGHT_DP
            val effectiveHeightForKpi = widgetHeightDp - if (showDailyExpenses) 56f else 0f
            val isTallBalancedForKpi = effectiveHeightForKpi >= TALL_BALANCED_HEIGHT_DP
            // 緊湊展開高度（如 250–284dp 的 4×3）同時顯示 KPI＋3 行進度卡＋日常小帳時，
            // 主動收斂內距與字級，確保 3 行進度卡具備充裕高度不裁切；若被呼叫於 <245dp 則禁止以 weight 壓扁進度卡。
            val compactDense = showAnyKpi && showMilestone && showDailyExpenses && !showBankSummary &&
                widgetHeightDp < DENSE_EXPANDED_COMFORTABLE_HEIGHT_DP
            val expandMilestoneToFill = fillWithoutSprite && showMilestone && !showBankSummary &&
                (!compactDense || widgetHeightDp >= DENSE_EXPANDED_MIN_EXPAND_HEIGHT_DP)
            // 高度不足（或同時顯示日常小帳條）且 KPI 與 3 行進度卡同場時，不讓 KPI 搶走 50% 權重，確保進度卡有充裕高度不截斷底行文字
            val expandKpiToFill = fillWithoutSprite && showAnyKpi && when {
                !showBankSummary && showMilestone -> isTallBalancedForKpi
                !showBankSummary -> true
                else -> shownBanksCount <= 1 && isTallBalancedForKpi
            }
            val expandBanksToFill = fillWithoutSprite && showBankSummary && shownBanksCount > 0
            // 僅當進度卡為唯一主要卡片（未顯示 KPI 且未顯示銀行）時才放大為大字級／寬間距 Hero 樣式
            val useHeroMilestoneStyle = expandMilestoneToFill && !showAnyKpi

            return DreamWidgetMilestoneLayoutSpec(
                expandKpiToFill = expandKpiToFill,
                expandMilestoneToFill = expandMilestoneToFill,
                expandBanksToFill = expandBanksToFill,
                useHeroMilestoneStyle = useHeroMilestoneStyle,
                compactDense = compactDense,
                sectionGapDp = when {
                    compactDense -> 6
                    isTallBalanced -> 10
                    else -> 8
                },
                milestoneVerticalPaddingDp = when {
                    compactDense -> 6
                    useHeroMilestoneStyle -> 11
                    isTallBalanced -> 9
                    else -> 8
                },
                milestoneInnerGapDp = when {
                    compactDense -> 4
                    useHeroMilestoneStyle -> 9
                    isTallBalanced -> 6
                    else -> 5
                },
                progressBarHeightDp = when {
                    compactDense -> 6
                    useHeroMilestoneStyle -> 9
                    else -> 7
                },
                progressTitleSp = when {
                    compactDense -> 11
                    useHeroMilestoneStyle -> 14
                    else -> 12
                },
                progressSubtextSp = when {
                    compactDense -> 10
                    useHeroMilestoneStyle -> 12
                    else -> 11
                },
                kpiVerticalPaddingDp = if (compactDense) 6 else 9,
                kpiLabelSp = if (compactDense) 10 else 11,
                kpiGapDp = if (compactDense) 1 else 3,
                kpiValueSp = when {
                    expandKpiToFill && !showMilestone -> 22
                    compactDense -> 16
                    else -> 18
                },
                dailyVerticalPaddingDp = if (compactDense) 5 else 7,
                dailyValueSp = if (compactDense) 12 else 13
            )
        }
    }
}

/**
 * 4×2 寬幅版（`WIDE_4X2`）進度卡副標顯示型態：
 * 明確表達單行標題右側要搭配哪一項輔助資訊，避免隱式 `if / else if` 判斷散落於 UI 層。
 */
internal enum class WideMilestoneSecondaryKind {
    PAYOFF,
    NEXT_MONTH_FREED,
    NONE
}

/**
 * 4×2 寬幅版（`WIDE_4X2`）桌面小工具版面權重與密度規格計算器：
 * 為什麼需要獨立規格：
 * 1. 將 `WidgetZeroFlickerProgressBar`（`AndroidRemoteViews`）由原本的水平 `Row` 改為 `Column`
 *    「標題列在上、滿寬進度條在下」結構，避免 `match_parent` + `defaultWeight()` 擠壓同列百分比文字；
 * 2. 依是否同時開啟 KPI、日常小帳與進度條，動態決定密度（緊湊 vs 標準）與剩餘高度分配，
 *    確保在「日常＋圓夢進度」等無 KPI 組合下由進度卡自然填滿，且不遺失已勾選的「下月自由預算」。
 */
internal data class DreamWidgetWideLayoutSpec(
    val expandKpiToFill: Boolean,
    val expandMilestoneToFill: Boolean,
    val expandBanksToFill: Boolean,
    val inlineSecondaryKind: WideMilestoneSecondaryKind,
    val showThirdLineNextMonthFreed: Boolean,
    val compactDensity: Boolean,
    val ultraCompactDensity: Boolean,
    val outerVerticalPaddingDp: Int,
    val sectionGapDp: Int,
    val dailyGapDp: Int,
    val compactHeader: Boolean,
    val hideHeaderSubtitle: Boolean,
    val kpiVerticalPaddingDp: Int,
    val kpiLabelSp: Int,
    val kpiGapDp: Int,
    val kpiValueSp: Int,
    val milestoneVerticalPaddingDp: Int,
    val milestoneInnerGapDp: Int,
    val progressBarHeightDp: Int,
    val dailyVerticalPaddingDp: Int,
    val dailyLabelSp: Int,
    val dailyValueSp: Int,
    val centerBodyVertically: Boolean
) {
    companion object {
        private const val DEFAULT_WIDE_HEIGHT_DP = 210f
        private const val ULTRA_COMPACT_HEIGHT_DP = 210f

        fun resolve(
            config: DreamWidgetDisplayConfig,
            showAnyKpi: Boolean,
            showMilestoneFooter: Boolean,
            showWideBanks: Boolean,
            showSpritePlayground: Boolean,
            widgetHeightDp: Float = DEFAULT_WIDE_HEIGHT_DP
        ): DreamWidgetWideLayoutSpec {
            val fillWithoutSprite = !showSpritePlayground
            val expandKpiToFill = fillWithoutSprite && showAnyKpi &&
                (!config.showDailyExpenses || (!showMilestoneFooter && !showWideBanks))
            val expandMilestoneToFill = fillWithoutSprite && !showAnyKpi && showMilestoneFooter && !showWideBanks
            val expandBanksToFill = fillWithoutSprite && showWideBanks && !showAnyKpi && !config.showDailyExpenses

            val inlineSecondaryKind = when {
                config.showEstimatedPayoff -> WideMilestoneSecondaryKind.PAYOFF
                config.showNextMonthFreed -> WideMilestoneSecondaryKind.NEXT_MONTH_FREED
                else -> WideMilestoneSecondaryKind.NONE
            }
            // 當同時勾選「預計圓夢」與「下月自由預算」且未同時開啟 KPI＋日常時，於第 3 行完整保留下月自由預算
            val showThirdLineNextMonthFreed =
                config.showEstimatedPayoff && config.showNextMonthFreed &&
                    (!showAnyKpi || !config.showDailyExpenses)
            val compactDensity = showAnyKpi && config.showDailyExpenses
            // 實機 4×2 高度低於 210dp 且同時開啟 KPI＋進度／銀行＋日常時啟用超緊湊垂直預算，避免任何文字或進度條標題被裁切
            val ultraCompactDensity = compactDensity && (showMilestoneFooter || showWideBanks) &&
                widgetHeightDp < ULTRA_COMPACT_HEIGHT_DP

            return DreamWidgetWideLayoutSpec(
                expandKpiToFill = expandKpiToFill,
                expandMilestoneToFill = expandMilestoneToFill,
                expandBanksToFill = expandBanksToFill,
                inlineSecondaryKind = inlineSecondaryKind,
                showThirdLineNextMonthFreed = showThirdLineNextMonthFreed,
                compactDensity = compactDensity,
                ultraCompactDensity = ultraCompactDensity,
                outerVerticalPaddingDp = when {
                    ultraCompactDensity -> 8
                    compactDensity -> 10
                    else -> 12
                },
                sectionGapDp = when {
                    ultraCompactDensity -> 4
                    compactDensity -> 6
                    else -> 8
                },
                dailyGapDp = if (ultraCompactDensity) 4 else 6,
                compactHeader = compactDensity,
                hideHeaderSubtitle = ultraCompactDensity,
                kpiVerticalPaddingDp = when {
                    ultraCompactDensity -> 5
                    compactDensity -> 6
                    else -> 9
                },
                kpiLabelSp = if (compactDensity) 10 else 11,
                kpiGapDp = if (compactDensity) 1 else 3,
                kpiValueSp = when {
                    ultraCompactDensity -> 15
                    compactDensity -> 16
                    expandKpiToFill && !showMilestoneFooter && !showWideBanks -> 21
                    else -> 17
                },
                milestoneVerticalPaddingDp = when {
                    ultraCompactDensity -> 5
                    compactDensity -> 6
                    else -> 7
                },
                milestoneInnerGapDp = when {
                    ultraCompactDensity -> 3
                    compactDensity -> 4
                    else -> 5
                },
                progressBarHeightDp = if (ultraCompactDensity) 5 else 6,
                dailyVerticalPaddingDp = when {
                    ultraCompactDensity -> 4
                    compactDensity -> 5
                    else -> 7
                },
                dailyLabelSp = if (ultraCompactDensity) 9 else 10,
                dailyValueSp = when {
                    ultraCompactDensity -> 11
                    compactDensity -> 12
                    else -> 13
                },
                centerBodyVertically = fillWithoutSprite && compactDensity && (showMilestoneFooter || showWideBanks)
            )
        }
    }
}

@Composable
private fun WidgetZeroFlickerProgressBar(
    context: Context,
    progress: Float,
    onPrimaryContainer: Boolean,
    themeSpec: DreamWidgetThemeSpec,
    modifier: GlanceModifier = GlanceModifier
) {
    val progressRemoteViews = DreamWidgetProgressBarFactory.buildRemoteViews(
        context = context,
        progress = progress,
        onPrimaryContainer = onPrimaryContainer,
        themeSpec = themeSpec
    )
    AndroidRemoteViews(
        remoteViews = progressRemoteViews,
        modifier = modifier
    )
}

private data class WidgetRawLedgerData(
    val installments: List<io.github.bojiunwang.dreambar.domain.model.InstallmentItem>,
    val bankSettings: List<io.github.bojiunwang.dreambar.domain.model.BankSetting>,
    val mortgages: List<io.github.bojiunwang.dreambar.domain.model.MortgageLoan>,
    val charityDonations: List<io.github.bojiunwang.dreambar.domain.model.CharityDonation>,
    val dailyExpenses: List<io.github.bojiunwang.dreambar.domain.model.DailyExpense>,
    val includeDonations: Boolean,
    val includeDailyExpenses: Boolean,
    val monthlyDailyBudget: Long?,
    val otherCharityBankLabel: String,
    val referenceDate: LocalDate,
    val updatedTimeText: String
)

@Composable
private fun DreamDashboardWidgetContent(
    context: Context,
    widgetSize: DpSize,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    dreamSpriteEnabled: Boolean,
    spriteState: DreamWidgetSpriteState,
    themeSpec: DreamWidgetThemeSpec
) {
    val sizeBucket = DreamWidgetSizeResolver.resolveSizeBucket(widgetSize)
    val isTall = sizeBucket == DreamWidgetSizeBucket.EXPANDED_4X4
    val isWide = sizeBucket != DreamWidgetSizeBucket.COMPACT_2X2
    val showSpritePlayground = DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
        sizeBucket = sizeBucket,
        config = config,
        snapshot = snapshot,
        dreamSpriteEnabled = dreamSpriteEnabled,
        widgetHeightDp = widgetSize.height.value
    )
    val wideSpec = if (sizeBucket == DreamWidgetSizeBucket.WIDE_4X2) {
        val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
        val showMilestoneFooter = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed
        val showWideBanks = config.showBankSummary && (!showAnyKpi || !showMilestoneFooter)
        DreamWidgetWideLayoutSpec.resolve(
            config = config,
            showAnyKpi = showAnyKpi,
            showMilestoneFooter = showMilestoneFooter,
            showWideBanks = showWideBanks,
            showSpritePlayground = showSpritePlayground,
            widgetHeightDp = widgetSize.height.value
        )
    } else {
        null
    }
    val numFmt = NumberFormat.getNumberInstance(Locale.US)

    val openDashboardAction = actionStartActivity(DreamWidgetIntentContract.createDashboardIntent(context))
    val quickAddAction = actionStartActivity(DreamWidgetIntentContract.createQuickAddIntent(context))
    val openDailyExpensesAction = actionStartActivity(DreamWidgetIntentContract.createDailyExpensesIntent(context))
    val quickAddDailyAction = actionStartActivity(DreamWidgetIntentContract.createQuickAddDailyExpenseIntent(context))
    val refreshAction = actionRunCallback<RefreshDreamWidgetAction>()
    val pokeSpriteAction = actionRunCallback<PokeWidgetSpriteAction>()

    // 點擊判斷分離原則：
    // 1. 若目前沒有顯示小精靈舞台，維持整張小工具點擊即開啟 App（右上「↻」與「＋」例外）。
    // 2. 若有顯示小精靈舞台，則小精靈以外的所有區域（標題、KPI、進度條、銀行清單）仍點擊即開啟 App，
    //    僅小精靈舞台獨立為純桌面互動熱區（左／中／右點擊與驚嚇反應），絕不誤開 App。
    val isTallBalanced = widgetSize.height >= 270.dp
    val outerHorizontalPaddingDp = if (isWide && isTallBalanced) 14 else 12
    val outerVerticalPaddingDp = when {
        wideSpec != null && wideSpec.compactDensity -> wideSpec.outerVerticalPaddingDp
        isWide && isTallBalanced -> 14
        else -> 12
    }
    val headerBottomGapDp = when {
        wideSpec != null && wideSpec.compactDensity -> wideSpec.sectionGapDp
        isTallBalanced -> 10
        else -> 8
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .padding(horizontal = outerHorizontalPaddingDp.dp, vertical = outerVerticalPaddingDp.dp)
            .let { mod ->
                if (!showSpritePlayground) {
                    mod.clickable(openDashboardAction, rippleOverride = R.drawable.bg_widget_no_ripple)
                } else {
                    mod
                }
            }
    ) {
        WidgetHeaderRow(
            context = context,
            snapshot = snapshot,
            config = config,
            isWide = isWide,
            compactHeader = wideSpec?.compactHeader == true,
            hideSubtitle = wideSpec?.hideHeaderSubtitle == true,
            onOpenDashboard = openDashboardAction,
            onRefresh = refreshAction,
            onQuickAdd = quickAddAction
        )

        Spacer(modifier = GlanceModifier.height(headerBottomGapDp.dp))

        if (!snapshot.hasAnyRecord) {
            WidgetEmptyBody(
                context = context,
                sizeBucket = sizeBucket,
                isWide = isWide,
                showSpritePlayground = showSpritePlayground,
                spriteState = spriteState,
                snapshot = snapshot,
                themeSpec = themeSpec,
                onQuickAdd = quickAddAction,
                onPokeSprite = pokeSpriteAction
            )
        } else if (isTall) {
            ExpandedDashboardBody(
                context = context,
                widgetHeightDp = widgetSize.height.value,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt,
                showSpritePlayground = showSpritePlayground,
                spriteState = spriteState,
                themeSpec = themeSpec,
                onOpenDashboard = openDashboardAction,
                onOpenDailyExpenses = openDailyExpensesAction,
                onQuickAddDaily = quickAddDailyAction,
                onPokeSprite = pokeSpriteAction
            )
        } else if (isWide && wideSpec != null) {
            WideDashboardBody(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt,
                showSpritePlayground = showSpritePlayground,
                spriteState = spriteState,
                themeSpec = themeSpec,
                wideSpec = wideSpec,
                onOpenDashboard = openDashboardAction,
                onOpenDailyExpenses = openDailyExpensesAction,
                onQuickAddDaily = quickAddDailyAction,
                onPokeSprite = pokeSpriteAction
            )
        } else {
            CompactDashboardBody(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt,
                showSpritePlayground = showSpritePlayground,
                spriteState = spriteState,
                themeSpec = themeSpec,
                onOpenDashboard = openDashboardAction,
                onOpenDailyExpenses = openDailyExpensesAction,
                onQuickAddDaily = quickAddDailyAction,
                onPokeSprite = pokeSpriteAction
            )
        }
    }
}

@Composable
private fun WidgetHeaderRow(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    isWide: Boolean,
    compactHeader: Boolean = false,
    hideSubtitle: Boolean = false,
    onOpenDashboard: Action,
    onRefresh: Action,
    onQuickAdd: Action
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 僅點擊左上角品牌圖示與標題列時才開啟 App，其餘卡片區域點擊皆不會跳出桌面
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .cornerRadius(12.dp)
                .clickable(onOpenDashboard, rippleOverride = R.drawable.bg_widget_no_ripple),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_stat_ledger),
                contentDescription = context.getString(R.string.widget_dashboard_title),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(20.dp)
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = context.getString(R.string.widget_dashboard_title),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = if (isWide && !compactHeader) 13.sp else 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (isWide && !hideSubtitle && snapshot.hasAnyRecord) {
                    val subtitle = if (snapshot.isAllPaidOff) {
                        context.getString(R.string.kpi_all_clear)
                    } else {
                        context.getString(
                            R.string.widget_header_active_summary,
                            snapshot.activeCount,
                            snapshot.updatedTimeText
                        )
                    }
                    Text(
                        text = subtitle,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = if (compactHeader) 9.sp else 10.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        if (config.showQuickActions) {
            val buttonSize = when {
                compactHeader && hideSubtitle -> 26.dp
                compactHeader -> 28.dp
                isWide -> 32.dp
                else -> 28.dp
            }
            val iconSize = when {
                compactHeader && hideSubtitle -> 14.dp
                compactHeader -> 15.dp
                isWide -> 17.dp
                else -> 15.dp
            }
            WidgetIconPillButton(
                iconRes = R.drawable.ic_widget_refresh,
                contentDescription = context.getString(R.string.widget_action_refresh),
                backgroundColor = GlanceTheme.colors.secondaryContainer,
                tintColor = GlanceTheme.colors.onSecondaryContainer,
                buttonSize = buttonSize,
                iconSize = iconSize,
                onClick = onRefresh
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            WidgetIconPillButton(
                iconRes = R.drawable.ic_widget_add,
                contentDescription = context.getString(R.string.widget_action_quick_add),
                backgroundColor = GlanceTheme.colors.primary,
                tintColor = GlanceTheme.colors.onPrimary,
                buttonSize = buttonSize,
                iconSize = iconSize,
                onClick = onQuickAdd
            )
        }
    }
}

@Composable
private fun WidgetIconPillButton(
    iconRes: Int,
    contentDescription: String,
    backgroundColor: ColorProvider,
    tintColor: ColorProvider,
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: Action
) {
    Box(
        modifier = GlanceModifier
            .size(buttonSize)
            .cornerRadius(buttonSize / 2)
            .background(backgroundColor)
            .clickable(onClick),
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
private fun WidgetEmptyBody(
    context: Context,
    sizeBucket: DreamWidgetSizeBucket,
    isWide: Boolean,
    showSpritePlayground: Boolean,
    spriteState: DreamWidgetSpriteState,
    snapshot: DreamWidgetSnapshot,
    themeSpec: DreamWidgetThemeSpec,
    onQuickAdd: Action,
    onPokeSprite: Action
) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .let { mod -> if (showSpritePlayground) mod else mod.defaultWeight() }
                .cornerRadius(16.dp)
                .background(GlanceTheme.colors.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = if (showSpritePlayground) 8.dp else 12.dp)
                .clickable(onQuickAdd, rippleOverride = R.drawable.bg_widget_no_ripple),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = context.getString(R.string.widget_empty_title),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = if (isWide) 13.sp else 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = context.getString(R.string.widget_empty_cta),
                style = TextStyle(
                    color = GlanceTheme.colors.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 2
            )
        }

        if (showSpritePlayground) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            WidgetSpritePlaygroundCard(
                context = context,
                spriteState = spriteState,
                snapshot = snapshot,
                sizeBucket = sizeBucket,
                themeSpec = themeSpec,
                onPokeSprite = onPokeSprite,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            )
        }
    }
}

/**
 * 2×2 精巧方塊排版：
 * - 若開啟小精靈且尚有剩餘空間，於底部展開小精靈互動舞台（點擊跑位＋做小動作）；
 * - 若未開啟小精靈，則自動以 `defaultWeight()` 將已啟用卡片撐滿整個 2×2 空間，不留空白。
 */
@Composable
private fun CompactDashboardBody(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat,
    showSpritePlayground: Boolean,
    spriteState: DreamWidgetSpriteState,
    themeSpec: DreamWidgetThemeSpec,
    onOpenDashboard: Action,
    onOpenDailyExpenses: Action,
    onQuickAddDaily: Action,
    onPokeSprite: Action
) {
    val hasPrimaryKpi = config.showMonthlyDue || config.showRemainingDebt
    val expandKpiToFill = !showSpritePlayground && hasPrimaryKpi && !config.showDailyExpenses
    val expandBankToFill = !showSpritePlayground && !hasPrimaryKpi && config.showBankSummary && !config.showDailyExpenses

    Column(modifier = GlanceModifier.fillMaxSize()) {
        // 小精靈以外的數據區維持「點擊即打開 App」；若無小精靈則由外層統一接手並撐滿高度
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .let { mod ->
                    if (showSpritePlayground) {
                        mod.clickable(onOpenDashboard, rippleOverride = R.drawable.bg_widget_no_ripple)
                    } else {
                        mod.defaultWeight()
                    }
                }
        ) {
        if (config.showMonthlyDue) {
            WidgetCompactKpiTile(
                label = context.getString(R.string.kpi_monthly_due),
                value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                backgroundColor = GlanceTheme.colors.secondaryContainer,
                labelColor = GlanceTheme.colors.onSecondaryContainer,
                valueColor = GlanceTheme.colors.onSecondaryContainer,
                valueSizeSp = if (expandKpiToFill && !config.showRemainingDebt && !config.showProgressBar) 20 else 17,
                modifier = GlanceModifier.fillMaxWidth().let { if (expandKpiToFill) it.defaultWeight() else it }
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
        } else if (config.showRemainingDebt) {
            WidgetCompactKpiTile(
                label = context.getString(R.string.kpi_remaining_debt),
                value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                backgroundColor = GlanceTheme.colors.surfaceVariant,
                labelColor = GlanceTheme.colors.onSurfaceVariant,
                valueColor = GlanceTheme.colors.onSurface,
                valueSizeSp = if (expandKpiToFill && !config.showProgressBar) 20 else 17,
                modifier = GlanceModifier.fillMaxWidth().let { if (expandKpiToFill) it.defaultWeight() else it }
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
        }

        if (config.showMonthlyDue && config.showRemainingDebt) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_label_remaining_short),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
        }

        if (config.showProgressBar) {
            val pct = (snapshot.overallProgress * 100f).roundToInt()
            // 採「標題在上、滿寬進度條在下」扁平 Column，避免 AndroidRemoteViews 在水平 Row 內擠壓同列文字
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (!showSpritePlayground && !hasPrimaryKpi && !config.showBankSummary) it.defaultWeight() else it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_progress_label_fmt, pct),
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(3.dp))
                WidgetZeroFlickerProgressBar(
                    context = context,
                    progress = snapshot.overallProgress,
                    onPrimaryContainer = false,
                    themeSpec = themeSpec,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp)
                )
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
        }

        if (config.showEstimatedPayoff) {
            val payoffText = snapshot.estimatedPayoffMonth ?: context.getString(R.string.kpi_all_clear)
            Text(
                text = context.getString(R.string.widget_payoff_compact_fmt, payoffText),
                style = TextStyle(
                    color = GlanceTheme.colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        } else if (config.showNextMonthFreed) {
            Text(
                text = context.getString(
                    R.string.kpi_next_month_freed,
                    "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                ),
                style = TextStyle(
                    color = GlanceTheme.colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }

        // 若使用者未勾選上方 KPI，於 2×2 直接呈現近期銀行帳單摘要
        if (!hasPrimaryKpi && config.showBankSummary) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            WidgetBankSummaryList(
                context = context,
                banks = snapshot.upcomingBanks.take(if (expandBankToFill) 3 else 2),
                numFmt = numFmt,
                compact = true,
                fillHeight = expandBankToFill,
                modifier = GlanceModifier.fillMaxWidth().let { if (expandBankToFill) it.defaultWeight() else it }
            )
        }

        if (config.showDailyExpenses) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            WidgetDailyExpenseStrip(
                context = context,
                snapshot = snapshot,
                numFmt = numFmt,
                compact = true,
                onOpenDaily = onOpenDailyExpenses,
                onQuickAddDaily = onQuickAddDaily,
                modifier = GlanceModifier.fillMaxWidth()
            )
        }
        }

        if (showSpritePlayground) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            WidgetSpritePlaygroundCard(
                context = context,
                spriteState = spriteState,
                snapshot = snapshot,
                sizeBucket = DreamWidgetSizeBucket.COMPACT_2X2,
                themeSpec = themeSpec,
                onPokeSprite = onPokeSprite,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            )
        }
    }
}

/**
 * 4×2 寬幅摘要卡排版：
 * - 有剩餘空間且啟用小精靈時，於下方展開寬幅小精靈跑道舞台；
 * - 未啟用小精靈時，讓已啟用的 KPI／進度／銀行區塊自動延展撐滿 4×2 高度。
 */
@Composable
private fun WideDashboardBody(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat,
    showSpritePlayground: Boolean,
    spriteState: DreamWidgetSpriteState,
    themeSpec: DreamWidgetThemeSpec,
    wideSpec: DreamWidgetWideLayoutSpec,
    onOpenDashboard: Action,
    onOpenDailyExpenses: Action,
    onQuickAddDaily: Action,
    onPokeSprite: Action
) {
    val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
    val showMilestoneFooter = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed
    val showWideBanks = config.showBankSummary && (!showAnyKpi || !showMilestoneFooter)
    val expandKpiToFill = wideSpec.expandKpiToFill
    val expandMilestoneToFill = wideSpec.expandMilestoneToFill
    val expandBanksToFill = wideSpec.expandBanksToFill

    Column(modifier = GlanceModifier.fillMaxSize()) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .let { mod ->
                    if (showSpritePlayground) {
                        mod.clickable(onOpenDashboard, rippleOverride = R.drawable.bg_widget_no_ripple)
                    } else {
                        mod.defaultWeight()
                    }
                },
            verticalAlignment = if (wideSpec.centerBodyVertically) Alignment.CenterVertically else Alignment.Top
        ) {
        if (showAnyKpi) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (expandKpiToFill) it.defaultWeight() else it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showMonthlyDue) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_monthly_due),
                        value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        labelColor = GlanceTheme.colors.onSecondaryContainer,
                        valueColor = GlanceTheme.colors.onSecondaryContainer,
                        valueSizeSp = wideSpec.kpiValueSp,
                        verticalPaddingDp = wideSpec.kpiVerticalPaddingDp,
                        labelSizeSp = wideSpec.kpiLabelSp,
                        labelValueGapDp = wideSpec.kpiGapDp,
                        modifier = GlanceModifier
                            .defaultWeight()
                            .let { if (expandKpiToFill) it.fillMaxHeight() else it }
                    )
                }
                if (config.showMonthlyDue && config.showRemainingDebt) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                }
                if (config.showRemainingDebt) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_remaining_debt),
                        value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        labelColor = GlanceTheme.colors.onSurfaceVariant,
                        valueColor = GlanceTheme.colors.onSurface,
                        valueSizeSp = wideSpec.kpiValueSp,
                        verticalPaddingDp = wideSpec.kpiVerticalPaddingDp,
                        labelSizeSp = wideSpec.kpiLabelSp,
                        labelValueGapDp = wideSpec.kpiGapDp,
                        modifier = GlanceModifier
                            .defaultWeight()
                            .let { if (expandKpiToFill) it.fillMaxHeight() else it }
                    )
                }
            }
        }

        if (showAnyKpi && showMilestoneFooter) {
            Spacer(modifier = GlanceModifier.height(wideSpec.sectionGapDp.dp))
        }

        if (showMilestoneFooter) {
            WidgetProgressMilestoneStrip(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt,
                themeSpec = themeSpec,
                layoutSpec = wideSpec,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (expandMilestoneToFill) it.defaultWeight() else it }
            )
        }

        // 當使用者關閉 KPI 或進度列並啟用銀行帳單時，於寬版直接呈現精簡銀行清單
        if (showWideBanks) {
            Spacer(modifier = GlanceModifier.height(wideSpec.sectionGapDp.dp))
            WidgetBankSummaryList(
                context = context,
                banks = snapshot.upcomingBanks.take(if (!showAnyKpi) 3 else 2),
                numFmt = numFmt,
                compact = true,
                fillHeight = expandBanksToFill,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (expandBanksToFill) it.defaultWeight() else it }
            )
        }

        if (config.showDailyExpenses) {
            Spacer(modifier = GlanceModifier.height(wideSpec.dailyGapDp.dp))
            WidgetDailyExpenseStrip(
                context = context,
                snapshot = snapshot,
                numFmt = numFmt,
                compact = false,
                onOpenDaily = onOpenDailyExpenses,
                onQuickAddDaily = onQuickAddDaily,
                verticalPaddingDp = wideSpec.dailyVerticalPaddingDp,
                labelSizeSp = wideSpec.dailyLabelSp,
                valueSizeSp = wideSpec.dailyValueSp,
                modifier = GlanceModifier.fillMaxWidth()
            )
        }
        }

        if (showSpritePlayground) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            WidgetSpritePlaygroundCard(
                context = context,
                spriteState = spriteState,
                snapshot = snapshot,
                sizeBucket = DreamWidgetSizeBucket.WIDE_4X2,
                themeSpec = themeSpec,
                onPokeSprite = onPokeSprite,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            )
        }
    }
}

/**
 * 4×4 完整儀表板展開排版：
 * - 開啟小精靈且下方有空間（例如關閉銀行摘要、關閉部分區塊或銀行筆數較少）時，顯示完整童話互動舞台；
 * - 未開啟小精靈時，自動依已啟用區塊放寬銀行上限並延展 KPI／進度卡片，完整填滿 4×4 版面。
 */
@Composable
private fun ExpandedDashboardBody(
    context: Context,
    widgetHeightDp: Float,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat,
    showSpritePlayground: Boolean,
    spriteState: DreamWidgetSpriteState,
    themeSpec: DreamWidgetThemeSpec,
    onOpenDashboard: Action,
    onOpenDailyExpenses: Action,
    onQuickAddDaily: Action,
    onPokeSprite: Action
) {
    val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
    val showMilestone = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed
    val fillWithoutSprite = !showSpritePlayground
    val bankLimit = DreamWidgetSpaceCalculator.expandedBankLimit(
        showAnyKpi = showAnyKpi,
        showMilestone = showMilestone,
        fillWithoutSprite = fillWithoutSprite
    )
    val shownBanks = if (config.showBankSummary) snapshot.upcomingBanks.take(bankLimit) else emptyList()
    val layoutSpec = DreamWidgetMilestoneLayoutSpec.resolve(
        widgetHeightDp = widgetHeightDp,
        showAnyKpi = showAnyKpi,
        showMilestone = showMilestone,
        showBankSummary = config.showBankSummary,
        shownBanksCount = shownBanks.size,
        fillWithoutSprite = fillWithoutSprite,
        showDailyExpenses = config.showDailyExpenses
    )
    val expandKpiToFill = layoutSpec.expandKpiToFill
    val expandMilestoneToFill = layoutSpec.expandMilestoneToFill
    val expandBanksToFill = layoutSpec.expandBanksToFill

    Column(modifier = GlanceModifier.fillMaxSize()) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .let { mod ->
                    if (showSpritePlayground) {
                        mod.clickable(onOpenDashboard, rippleOverride = R.drawable.bg_widget_no_ripple)
                    } else {
                        mod.defaultWeight()
                    }
                }
        ) {
        if (showAnyKpi) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (expandKpiToFill) it.defaultWeight() else it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showMonthlyDue) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_monthly_due),
                        value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        labelColor = GlanceTheme.colors.onSecondaryContainer,
                        valueColor = GlanceTheme.colors.onSecondaryContainer,
                        valueSizeSp = layoutSpec.kpiValueSp,
                        verticalPaddingDp = layoutSpec.kpiVerticalPaddingDp,
                        labelSizeSp = layoutSpec.kpiLabelSp,
                        labelValueGapDp = layoutSpec.kpiGapDp,
                        modifier = GlanceModifier
                            .defaultWeight()
                            .let { if (expandKpiToFill) it.fillMaxHeight() else it }
                    )
                }
                if (config.showMonthlyDue && config.showRemainingDebt) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                }
                if (config.showRemainingDebt) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_remaining_debt),
                        value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        labelColor = GlanceTheme.colors.onSurfaceVariant,
                        valueColor = GlanceTheme.colors.onSurface,
                        valueSizeSp = layoutSpec.kpiValueSp,
                        verticalPaddingDp = layoutSpec.kpiVerticalPaddingDp,
                        labelSizeSp = layoutSpec.kpiLabelSp,
                        labelValueGapDp = layoutSpec.kpiGapDp,
                        modifier = GlanceModifier
                            .defaultWeight()
                            .let { if (expandKpiToFill) it.fillMaxHeight() else it }
                    )
                }
            }
            if (showMilestone || config.showDailyExpenses || config.showBankSummary) {
                Spacer(modifier = GlanceModifier.height(layoutSpec.sectionGapDp.dp))
            }
        }

        if (showMilestone) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (expandMilestoneToFill) it.defaultWeight() else it }
                    .cornerRadius(16.dp)
                    .background(GlanceTheme.colors.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = layoutSpec.milestoneVerticalPaddingDp.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.showProgressBar) {
                        val pct = (snapshot.overallProgress * 100f).roundToInt()
                        Text(
                            text = context.getString(R.string.widget_progress_label_fmt, pct),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = layoutSpec.progressTitleSp.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                    } else {
                        Spacer(modifier = GlanceModifier.defaultWeight())
                    }
                    if (config.showEstimatedPayoff) {
                        val payoff = snapshot.estimatedPayoffMonth ?: context.getString(R.string.kpi_all_clear)
                        Text(
                            text = context.getString(R.string.widget_payoff_compact_fmt, payoff),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = layoutSpec.progressSubtextSp.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
                if (config.showProgressBar) {
                    Spacer(modifier = GlanceModifier.height(layoutSpec.milestoneInnerGapDp.dp))
                    WidgetZeroFlickerProgressBar(
                        context = context,
                        progress = snapshot.overallProgress,
                        onPrimaryContainer = true,
                        themeSpec = themeSpec,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(layoutSpec.progressBarHeightDp.dp)
                    )
                }
                if (config.showNextMonthFreed) {
                    Spacer(modifier = GlanceModifier.height(layoutSpec.milestoneInnerGapDp.dp))
                    Text(
                        text = context.getString(
                            R.string.kpi_next_month_freed,
                            "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                        ),
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = layoutSpec.progressSubtextSp.sp
                        ),
                        maxLines = 1
                    )
                }
            }
            if (config.showDailyExpenses || config.showBankSummary) {
                Spacer(modifier = GlanceModifier.height(layoutSpec.sectionGapDp.dp))
            }
        }

        if (config.showDailyExpenses) {
            WidgetDailyExpenseStrip(
                context = context,
                snapshot = snapshot,
                numFmt = numFmt,
                compact = false,
                onOpenDaily = onOpenDailyExpenses,
                onQuickAddDaily = onQuickAddDaily,
                verticalPaddingDp = layoutSpec.dailyVerticalPaddingDp,
                valueSizeSp = layoutSpec.dailyValueSp,
                modifier = GlanceModifier.fillMaxWidth()
            )
            if (config.showBankSummary) {
                Spacer(modifier = GlanceModifier.height(layoutSpec.sectionGapDp.dp))
            }
        }

        if (config.showBankSummary) {
            Text(
                text = context.getString(R.string.widget_upcoming_banks_title),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            WidgetBankSummaryList(
                context = context,
                banks = shownBanks,
                numFmt = numFmt,
                compact = false,
                fillHeight = expandBanksToFill,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (expandBanksToFill) it.defaultWeight() else it }
            )
        }
        }

        if (showSpritePlayground) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            WidgetSpritePlaygroundCard(
                context = context,
                spriteState = spriteState,
                snapshot = snapshot,
                sizeBucket = DreamWidgetSizeBucket.EXPANDED_4X4,
                themeSpec = themeSpec,
                onPokeSprite = onPokeSprite,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            )
        }
    }
}

/**
 * 桌面小工具小精靈統一零閃爍互動舞台卡片：
 * - 固定只渲染單一 `AndroidRemoteViews(widget_sprite_walk_flipper)`（內含氣泡文字、底部共享虛線跑道、
 *   8 幀原生 `ViewFlipper` 自主散步與 3 區預綁定驚嚇層），Glance 樹結構永不切換。
 * - 點擊左／中／右透明無波紋熱區時，由 `PokeWidgetSpriteAction` 透過 `partiallyUpdateAppWidget()`
 *   就地切換可見度與台詞，1.5 秒後再就地恢復散步：全程不重建整張小工具、其他卡片 0 閃爍且絕不開啟 App。
 */
@Composable
private fun WidgetSpritePlaygroundCard(
    context: Context,
    spriteState: DreamWidgetSpriteState,
    snapshot: DreamWidgetSnapshot,
    sizeBucket: DreamWidgetSizeBucket,
    themeSpec: DreamWidgetThemeSpec,
    @Suppress("UNUSED_PARAMETER") onPokeSprite: Action,
    modifier: GlanceModifier = GlanceModifier
) {
    val bubbleText = context.getString(spriteState.resolveBubbleRes(snapshot))
    val isCompact = sizeBucket == DreamWidgetSizeBucket.COMPACT_2X2

    val tapLeftAction = actionRunCallback<PokeWidgetSpriteAction>(
        actionParametersOf(PokeWidgetSpriteAction.TARGET_ZONE_PARAM to DreamWidgetSpriteState.ZONE_LEFT)
    )
    val tapCenterAction = actionRunCallback<PokeWidgetSpriteAction>(
        actionParametersOf(PokeWidgetSpriteAction.TARGET_ZONE_PARAM to DreamWidgetSpriteState.ZONE_CENTER)
    )
    val tapRightAction = actionRunCallback<PokeWidgetSpriteAction>(
        actionParametersOf(PokeWidgetSpriteAction.TARGET_ZONE_PARAM to DreamWidgetSpriteState.ZONE_RIGHT)
    )

    val stageRemoteViews = DreamWidgetSpriteRenderer.buildWalkingRemoteViews(
        context = context,
        state = spriteState,
        sizeBucket = sizeBucket,
        bubbleText = bubbleText,
        themeSpec = themeSpec
    )

    // 固定單一 AndroidRemoteViews + 三等分無波紋透明熱區：點擊與恢復全程就地更新，絕不閃爍其他區塊
    Box(
        modifier = modifier
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = if (isCompact) 4.dp else 6.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidRemoteViews(
            remoteViews = stageRemoteViews,
            modifier = GlanceModifier.fillMaxSize()
        )
        Row(modifier = GlanceModifier.fillMaxSize()) {
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .clickable(tapLeftAction, rippleOverride = R.drawable.bg_widget_no_ripple)
            ) {}
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .clickable(tapCenterAction, rippleOverride = R.drawable.bg_widget_no_ripple)
            ) {}
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .clickable(tapRightAction, rippleOverride = R.drawable.bg_widget_no_ripple)
            ) {}
        }
    }
}

@Composable
private fun WidgetCompactKpiTile(
    label: String,
    value: String,
    backgroundColor: ColorProvider,
    labelColor: ColorProvider,
    valueColor: ColorProvider,
    valueSizeSp: Int,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .cornerRadius(14.dp)
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TextStyle(color = labelColor, fontSize = 10.sp),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        Text(
            text = value,
            style = TextStyle(
                color = valueColor,
                fontSize = valueSizeSp.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetKpiCard(
    label: String,
    value: String,
    backgroundColor: ColorProvider,
    labelColor: ColorProvider,
    valueColor: ColorProvider,
    valueSizeSp: Int = 17,
    verticalPaddingDp: Int = 9,
    labelSizeSp: Int = 11,
    labelValueGapDp: Int = 3,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .cornerRadius(16.dp)
            .background(backgroundColor)
            .padding(horizontal = 12.dp, vertical = verticalPaddingDp.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = labelColor,
                fontSize = labelSizeSp.sp
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(labelValueGapDp.dp))
        // 依金額字串長度自適應微調字級，避免 7 位數以上大額待解鎖金額在 4×2 寬版小工具右側被截斷
        val adaptiveFontSp = when {
            value.length >= 12 -> (valueSizeSp - 4).coerceAtLeast(12)
            value.length >= 10 -> (valueSizeSp - 2).coerceAtLeast(13)
            else -> valueSizeSp
        }
        Text(
            text = value,
            style = TextStyle(
                color = valueColor,
                fontSize = adaptiveFontSp.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

/**
 * 4×2 寬幅版「圓夢進度」摘要卡：
 * 為什麼從單行 `Row` 改為扁平 `Column`（文字標題列在上、滿寬進度條在下）：
 * 1. `WidgetZeroFlickerProgressBar` 內層為 `AndroidRemoteViews`（根節點 `layout_width="match_parent"`），
 *    在 Glance 編譯成的水平 `LinearLayout` 中搭配 `defaultWeight()` 容易擠壓同列百分比文字；
 * 2. 改為雙行卡片並對齊 4×4 與設定頁預覽顯示完整「總圓夢進度 XX%」標題，
 *    同時在空間允許時保留第 3 行「下月自由預算」，避免使用者勾選的資訊被悄悄隱藏。
 */
@Composable
private fun WidgetProgressMilestoneStrip(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat,
    themeSpec: DreamWidgetThemeSpec,
    layoutSpec: DreamWidgetWideLayoutSpec,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .cornerRadius(14.dp)
            .background(GlanceTheme.colors.primaryContainer)
            .padding(horizontal = 10.dp, vertical = layoutSpec.milestoneVerticalPaddingDp.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val hasHeaderRow = config.showProgressBar || layoutSpec.inlineSecondaryKind != WideMilestoneSecondaryKind.NONE
        if (hasHeaderRow) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showProgressBar) {
                    val pct = (snapshot.overallProgress * 100f).roundToInt()
                    Text(
                        text = context.getString(R.string.widget_progress_label_fmt, pct),
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                when (layoutSpec.inlineSecondaryKind) {
                    WideMilestoneSecondaryKind.PAYOFF -> {
                        if (config.showProgressBar) Spacer(modifier = GlanceModifier.width(8.dp))
                        val payoff = snapshot.estimatedPayoffMonth ?: context.getString(R.string.kpi_all_clear)
                        Text(
                            text = context.getString(R.string.widget_payoff_compact_fmt, payoff),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            modifier = if (config.showProgressBar) GlanceModifier else GlanceModifier.defaultWeight()
                        )
                    }
                    WideMilestoneSecondaryKind.NEXT_MONTH_FREED -> {
                        if (config.showProgressBar) Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = context.getString(
                                R.string.kpi_next_month_freed,
                                "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                            ),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            modifier = if (config.showProgressBar) GlanceModifier else GlanceModifier.defaultWeight()
                        )
                    }
                    WideMilestoneSecondaryKind.NONE -> Unit
                }
            }
        }
        if (config.showProgressBar) {
            Spacer(modifier = GlanceModifier.height(layoutSpec.milestoneInnerGapDp.dp))
            WidgetZeroFlickerProgressBar(
                context = context,
                progress = snapshot.overallProgress,
                onPrimaryContainer = true,
                themeSpec = themeSpec,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(layoutSpec.progressBarHeightDp.dp)
            )
        }
        if (layoutSpec.showThirdLineNextMonthFreed) {
            Spacer(modifier = GlanceModifier.height(layoutSpec.milestoneInnerGapDp.dp))
            Text(
                text = context.getString(
                    R.string.kpi_next_month_freed,
                    "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                ),
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WidgetBankSummaryList(
    context: Context,
    banks: List<DreamWidgetBankItem>,
    numFmt: NumberFormat,
    compact: Boolean,
    fillHeight: Boolean = false,
    modifier: GlanceModifier = GlanceModifier
) {
    if (banks.isEmpty()) {
        Text(
            text = context.getString(R.string.widget_upcoming_banks_empty),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp
            ),
            maxLines = 1
        )
        return
    }

    Column(modifier = modifier) {
        banks.forEachIndexed { index, bank ->
            if (index > 0) {
                Spacer(modifier = GlanceModifier.height(if (compact) 4.dp else 6.dp))
            }
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .let { if (fillHeight) it.defaultWeight() else it }
                    .cornerRadius(12.dp)
                    .background(GlanceTheme.colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = if (compact) 5.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = bank.bankName,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = if (compact) 11.sp else 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    if (!compact) {
                        val dueLabel = bank.paymentDueDay?.let {
                            context.getString(R.string.widget_bank_due_day_fmt, it)
                        } ?: context.getString(R.string.widget_bank_due_day_unset)
                        Text(
                            text = dueLabel,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 10.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "NT$${numFmt.format(bank.monthlyDue)}",
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = if (compact) 11.sp else 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 桌面小工具「日常小帳」精簡摘要條：
 * - 左側點擊直接前往帳本頁的「日常小帳」檢視明細與圖表；
 * - 右側「＋記一筆」膠囊按鈕一鍵從桌面開啟快速記帳表單，輕鬆培養記帳好習慣。
 */
@Composable
private fun WidgetDailyExpenseStrip(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    numFmt: NumberFormat,
    compact: Boolean,
    onOpenDaily: Action,
    onQuickAddDaily: Action,
    verticalPaddingDp: Int? = null,
    labelSizeSp: Int? = null,
    valueSizeSp: Int? = null,
    modifier: GlanceModifier = GlanceModifier
) {
    val resolvedVerticalPadding = verticalPaddingDp ?: if (compact) 5 else 7
    val resolvedLabelSp = labelSizeSp ?: if (compact) 9 else 10
    val resolvedValueSp = valueSizeSp ?: if (compact) 11 else 13
    Row(
        modifier = modifier
            .cornerRadius(14.dp)
            .background(GlanceTheme.colors.tertiaryContainer)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = resolvedVerticalPadding.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(onOpenDaily, rippleOverride = R.drawable.bg_widget_no_ripple)
        ) {
            val budgetPct = if ((snapshot.dailyMonthlyBudget ?: 0L) > 0L) {
                (snapshot.dailyBudgetUsageRatio * 100f).roundToInt()
            } else {
                null
            }
            val labelText = if (budgetPct != null) {
                context.getString(R.string.widget_daily_budget_pct_fmt, budgetPct)
            } else {
                context.getString(R.string.widget_daily_strip_label)
            }
            Text(
                text = labelText,
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = resolvedLabelSp.sp
                ),
                maxLines = 1
            )
            Text(
                text = "NT$${numFmt.format(snapshot.dailyMonthTotal)}",
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = resolvedValueSp.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = GlanceModifier.width(6.dp))
        Box(
            modifier = GlanceModifier
                .cornerRadius(12.dp)
                .background(GlanceTheme.colors.tertiary)
                .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = if (compact) 4.dp else 5.dp)
                .clickable(onQuickAddDaily),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = context.getString(R.string.widget_daily_quick_log_label),
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiary,
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}
