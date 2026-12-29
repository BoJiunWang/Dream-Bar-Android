package io.github.bojiunwang.dreambar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 檔案層級：Widget / 桌面小工具 Receiver、即時刷新 ActionCallback 與更新門面
 * 套用模式：Facade Pattern + Command Pattern (`ActionCallback`) + Cancellable Debounce Scheduler
 * 原生 API：GlanceAppWidgetReceiver、GlanceAppWidgetManager、requestPinGlanceAppWidget
 *
 * 為什麼這樣設計（Why）：
 * 1. `RefreshDreamWidgetAction` 與 `PokeWidgetSpriteAction` 嚴格採用零參數公開建構子並搭配 ProGuard `-keep`，
 *    確保 Release R8 混淆後點擊不會拋出 `NoSuchMethodException`。
 * 2. Jetpack Glance 會依序序列化執行同張小工具的 `ActionCallback`；若在 `onAction()` 內直接呼叫 `delay()`，
 *    連續點擊會被迫排隊並延後依序重播。因此將「驚嚇 1.5 秒後恢復散步」抽離為非阻塞、可即時取消的
 *    `SpriteStartleRecoveryScheduler`，確保每次點擊毫秒級反應、連續點擊只重設最新計時器絕不堆積排隊。
 * 3. `DreamDashboardWidgetUpdater` 封裝所有小工具生命週期更新與釘選流程，讓 Repository、ViewModel、
 *    設定頁與工具箱都能安全觸發而不耦合 Glance 內部實作。
 */
class DreamDashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DreamDashboardGlanceWidget()

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        // SizeMode.Single 下使用者在桌面縮放小工具（2×2 ↔ 4×2 ↔ 4×4）時，將新尺寸寫入 Preferences 並立即重算版面與高解析小精靈
        // 注意：super.onAppWidgetOptionsChanged 已由 GlanceAppWidgetReceiver 呼叫 goAsync()，此處不可重複呼叫以免拋出例外
        val appContext = context.applicationContext
        val resolvedSize = DreamWidgetSizeResolver.resolveSizeDp(appContext, newOptions)
        resizeScope.launch {
            try {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                SpriteStartleRecoveryScheduler.cancel(glanceId)
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        if (resolvedSize != null) {
                            this[DreamWidgetStateKeys.WIDGET_WIDTH_DP] = resolvedSize.width.value.toInt()
                            this[DreamWidgetStateKeys.WIDGET_HEIGHT_DP] = resolvedSize.height.value.toInt()
                        }
                        this[DreamWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
                    }
                }
                DreamDashboardGlanceWidget().update(appContext, glanceId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 略過尚未就緒的 widgetId
            }
        }
    }

    companion object {
        private val resizeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/**
 * 桌面小工具小精靈驚嚇自動平復排程器（每張小工具獨立維護單一可取消計時任務）：
 * - 每次新點擊都會立刻 `cancel()` 舊的恢復計時，避免在 Glance `ActionCallback` 內 `delay()` 阻塞後續點擊。
 */
internal object SpriteStartleRecoveryScheduler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingJobs = ConcurrentHashMap<Any, Job>()

    /**
     * 取消指定小工具尚未到期的恢復散步排程。
     */
    fun cancel(key: Any) {
        pendingJobs.remove(key)?.cancel()
    }

    /**
     * 排程非阻塞恢復任務：先取消同一小工具的舊任務，僅在等待期間未被再次點擊時才執行恢復動作。
     */
    fun schedule(
        key: Any,
        delayMs: Long,
        onRecover: suspend () -> Unit
    ): Job {
        pendingJobs.remove(key)?.cancel()
        val job = scope.launch {
            delay(delayMs)
            try {
                onRecover()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 靜默吞掉背景恢復例外，避免干擾系統桌面程序
            }
        }
        pendingJobs[key] = job
        job.invokeOnCompletion {
            pendingJobs.remove(key, job)
        }
        return job
    }

    internal fun activeCountForTest(): Int = pendingJobs.size
}

/**
 * 桌面小工具頂部「重新整理」按鈕動作：
 * 推升該小工具的 `REFRESH_REVISION` 狀態、讓小精靈自然換個新位置與動作，並立即重讀本地 Room 資料與重繪畫面。
 */
class RefreshDreamWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            SpriteStartleRecoveryScheduler.cancel(glanceId)
            val now = System.currentTimeMillis()
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                val nextSprite = DreamWidgetStateKeys.readSpriteState(prefs).nextAutonomousWander(now)
                prefs.toMutablePreferences().apply {
                    DreamWidgetStateKeys.writeSpriteState(this, nextSprite)
                    this[DreamWidgetStateKeys.REFRESH_REVISION] = now
                }
            }
            DreamDashboardGlanceWidget().update(context, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 背景更新失敗時靜默吞掉，避免干擾系統桌面程序
        }
    }
}

/**
 * 桌面小工具小精靈舞台點擊互動動作（零閃爍原地局部更新版）：
 * 1. 透過 `AppWidgetManager.partiallyUpdateAppWidget()` 僅就地切換 `widget_sprite_walk_flipper` 內部的
 *    氣泡文字與驚嚇層可見度（0 張 Bitmap、不觸發 Glance 重建與整張小工具重繪），徹底消除點擊時其他卡片閃爍！
 * 2. 絕不在 `onAction()` 內 `delay()` 阻塞 Glance 動作佇列：更新完成即立刻返回，連續點擊每次皆毫秒級反應，
 *    並由 `SpriteStartleRecoveryScheduler` 於最後一次點擊 1.5 秒後同樣以 `partiallyUpdateAppWidget()` 無閃爍恢復散步。
 */
class PokeWidgetSpriteAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            val appContext = context.applicationContext
            val targetZone = parameters[TARGET_ZONE_PARAM]
            // 立刻取消先前的恢復計時，避免舊的恢復任務蓋掉剛剛的新點擊
            SpriteStartleRecoveryScheduler.cancel(glanceId)

            val savedLanguage = LocaleHelper.getSavedLanguage(appContext)
            val localizedContext = LocaleHelper.wrapContext(appContext, savedLanguage)
            val appWidgetId = try {
                GlanceAppWidgetManager(appContext).getAppWidgetId(glanceId)
            } catch (_: Throwable) {
                AppWidgetManager.INVALID_APPWIDGET_ID
            }

            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val appWidgetManager = AppWidgetManager.getInstance(appContext)
                val startledBubble = localizedContext.getString(R.string.widget_sprite_bubble_startled)
                val startlePartial = DreamWidgetSpriteRenderer.buildStartlePartialRemoteViews(
                    context = localizedContext,
                    targetZone = targetZone,
                    startledBubbleText = startledBubble
                )
                appWidgetManager.partiallyUpdateAppWidget(appWidgetId, startlePartial)

                val tapCount = calmCycleCounters
                    .computeIfAbsent(appWidgetId) { AtomicInteger(0) }
                    .incrementAndGet()

                // 非阻塞背景排程：最後一次點擊經過 1.5 秒後若無新互動，同樣以零閃爍局部更新恢復自主散步
                SpriteStartleRecoveryScheduler.schedule(
                    key = glanceId,
                    delayMs = STARTLE_RECOVERY_DELAY_MS
                ) {
                    val freshLang = LocaleHelper.getSavedLanguage(appContext)
                    val freshLocalized = LocaleHelper.wrapContext(appContext, freshLang)
                    val calmAction = WidgetSpriteAction.autonomousFromIndex(tapCount)
                    val calmBubble = freshLocalized.getString(calmAction.bubbleRes)
                    val recoverPartial = DreamWidgetSpriteRenderer.buildRecoverPartialRemoteViews(
                        context = freshLocalized,
                        calmBubbleText = calmBubble
                    )
                    appWidgetManager.partiallyUpdateAppWidget(appWidgetId, recoverPartial)
                }
                return
            }

            // 備援路徑（僅當 glanceId 尚未對應實體 appWidgetId 時使用）
            var startledPokeCount = -1
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                val current = DreamWidgetStateKeys.readSpriteState(prefs)
                val startled = current.nextAfterStartleTap(targetZone)
                startledPokeCount = startled.pokeCount
                prefs.toMutablePreferences().apply {
                    DreamWidgetStateKeys.writeSpriteState(this, startled)
                }
            }
            DreamDashboardGlanceWidget().update(appContext, glanceId)

            val capturedCount = startledPokeCount
            SpriteStartleRecoveryScheduler.schedule(
                key = glanceId,
                delayMs = STARTLE_RECOVERY_DELAY_MS
            ) {
                var shouldResumeWalk = false
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    val latest = DreamWidgetStateKeys.readSpriteState(prefs)
                    if (latest.action == WidgetSpriteAction.STARTLED && latest.pokeCount == capturedCount) {
                        shouldResumeWalk = true
                        prefs.toMutablePreferences().apply {
                            DreamWidgetStateKeys.writeSpriteState(this, latest.recoverFromStartle())
                        }
                    } else {
                        prefs
                    }
                }
                if (shouldResumeWalk) {
                    DreamDashboardGlanceWidget().update(appContext, glanceId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 靜默吞掉避免干擾系統桌面程序
        }
    }

    companion object {
        val TARGET_ZONE_PARAM: ActionParameters.Key<Int> = ActionParameters.Key("sprite_target_zone")
        private const val STARTLE_RECOVERY_DELAY_MS = 1_500L
        private val calmCycleCounters = ConcurrentHashMap<Int, AtomicInteger>()
    }
}

/**
 * 統一管理所有夢想儀表板桌面小工具的刷新、單卡設定寫入與一鍵釘選請求。
 */
object DreamDashboardWidgetUpdater {

    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updateMutex = Mutex()

    /**
     * 以應用程式層級協程立即非阻塞刷新所有桌面小工具。
     * 為什麼需要它：切換深淺主題時 `UiModeManager.setApplicationNightMode()` 會重建 `MainActivity`，
     * 若僅依賴 Activity 內的 `LaunchedEffect(delay)` 會在重建瞬間被取消；改由應用層級 Scope 執行可確保零延遲送達小工具。
     */
    fun launchUpdateAll(context: Context) {
        val appContext = context.applicationContext
        updateScope.launch {
            updateAll(appContext)
        }
    }

    /**
     * 刷新桌面上所有已擺放的夢想儀表板小工具（例如帳本新增／編輯／刪除／雲端同步／切換帳號或開關小精靈後）。
     */
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        updateMutex.withLock {
            try {
                val manager = GlanceAppWidgetManager(appContext)
                val glanceIds = manager.getGlanceIds(DreamDashboardGlanceWidget::class.java)
                if (glanceIds.isNotEmpty()) {
                    val widget = DreamDashboardGlanceWidget()
                    val revision = System.currentTimeMillis()
                    for ((idx, glanceId) in glanceIds.withIndex()) {
                        SpriteStartleRecoveryScheduler.cancel(glanceId)
                        updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                            val nextSprite = DreamWidgetStateKeys.readSpriteState(prefs)
                                .nextAutonomousWander(revision + idx * 17L)
                            prefs.toMutablePreferences().apply {
                                DreamWidgetStateKeys.writeSpriteState(this, nextSprite)
                                this[DreamWidgetStateKeys.REFRESH_REVISION] = revision
                            }
                        }
                        widget.update(appContext, glanceId)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 無桌面小工具或測試環境無 AppWidgetManager 服務時安全略過
            }
        }
        // 同步刷新第二種獨立「日常記帳快手」小工具，確保任何帳務／主題／語系變動即時同步兩張小工具
        DailyBookkeepingWidgetUpdater.updateAll(appContext)
    }

    /**
     * 讀取指定 appWidgetId 的既有自訂顯示設定；若尚未客製則繼承工具箱預設模板。
     */
    suspend fun loadConfigForWidget(context: Context, appWidgetId: Int): DreamWidgetDisplayConfig {
        val appContext = context.applicationContext
        val defaultConfig = PreferencesRepository(appContext).loadDefaultWidgetConfig()
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return defaultConfig
        return try {
            val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
            val prefs = getAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId)
            DreamWidgetStateKeys.readDisplayConfig(prefs, fallbackDefault = defaultConfig)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            defaultConfig
        }
    }

    /**
     * 寫入指定 appWidgetId 的獨立顯示設定並立即刷新該張小工具。
     */
    suspend fun saveConfigForWidget(
        context: Context,
        appWidgetId: Int,
        config: DreamWidgetDisplayConfig
    ) {
        val appContext = context.applicationContext
        val safeConfig = config.ensureAtLeastOneSectionEnabled()
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        try {
            val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    DreamWidgetStateKeys.writeDisplayConfig(this, safeConfig)
                }
            }
            DreamDashboardGlanceWidget().update(appContext, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 略過無效 widgetId
        }
    }

    /**
     * 更新工具箱預設小工具模板；若 `applyToAllExisting` 為 true，一併套用至桌面上所有現有小工具。
     */
    suspend fun saveDefaultTemplate(
        context: Context,
        config: DreamWidgetDisplayConfig,
        applyToAllExisting: Boolean
    ) {
        val appContext = context.applicationContext
        val safeConfig = config.ensureAtLeastOneSectionEnabled()
        PreferencesRepository(appContext).saveDefaultWidgetConfig(safeConfig)
        try {
            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(DreamDashboardGlanceWidget::class.java)
            val widget = DreamDashboardGlanceWidget()
            for (glanceId in glanceIds) {
                if (applyToAllExisting) {
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            DreamWidgetStateKeys.writeDisplayConfig(this, safeConfig)
                        }
                    }
                } else {
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[DreamWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
                        }
                    }
                }
                widget.update(appContext, glanceId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 安全略過
        }
    }

    /**
     * 呼叫 Android 原生釘選對話框，將夢想儀表板小工具一鍵釘選到使用者主畫面。
     */
    suspend fun requestPinWidget(context: Context): Boolean {
        return try {
            GlanceAppWidgetManager(context).requestPinGlanceAppWidget(
                receiver = DreamDashboardWidgetReceiver::class.java,
                preview = DreamDashboardGlanceWidget(),
                previewState = DpSize(250.dp, 130.dp)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }
}
