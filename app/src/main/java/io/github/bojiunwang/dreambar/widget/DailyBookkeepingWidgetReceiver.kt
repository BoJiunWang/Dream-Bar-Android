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
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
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

/**
 * 檔案層級：Widget / 日常記帳快手桌面小工具 Receiver、背景一鍵入帳與復原動作、更新門面
 * 套用模式：Facade Pattern + Command Pattern (`ActionCallback`) + Cancellable Auto-Dismiss Scheduler
 * 原生 API：GlanceAppWidgetReceiver、GlanceAppWidgetManager、requestPinGlanceAppWidget
 *
 * 為什麼這樣設計（Why）：
 * 1. 與原「夢想進度儀表板」各自擁有獨立 `GlanceAppWidgetReceiver`，使用者可在桌面分開擺放、
 *    獨立縮放與個別客製顯示項目，完全互不干擾。
 * 2. 所有 `ActionCallback`（刷新、一鍵快捷模板入帳、一鍵復原）嚴格保留公開無參建構子，
 *    配合 `proguard-rules.pro` 確保 Release R8 混淆後點擊零崩潰。
 * 3. 快捷入帳確認橫幅使用獨立可取消排程器（`BookkeepingFeedbackDismissScheduler`）於 8 秒後
 *    自動收合，不在 `ActionCallback.onAction` 內阻塞等待，確保連續點擊快捷模板毫秒級反應。
 */
class DailyBookkeepingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyBookkeepingGlanceWidget()

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val appContext = context.applicationContext
        val resolvedSize = DreamWidgetSizeResolver.resolveSizeDp(appContext, newOptions)
        resizeScope.launch {
            try {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        if (resolvedSize != null) {
                            this[BookkeepingWidgetStateKeys.WIDGET_WIDTH_DP] = resolvedSize.width.value.toInt()
                            this[BookkeepingWidgetStateKeys.WIDGET_HEIGHT_DP] = resolvedSize.height.value.toInt()
                        }
                        this[BookkeepingWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
                    }
                }
                DailyBookkeepingGlanceWidget().update(appContext, glanceId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 略過尚未就緒的 widgetId
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        appWidgetIds.forEach { appWidgetId ->
            try {
                val glanceId = manager.getGlanceIdBy(appWidgetId)
                BookkeepingFeedbackDismissScheduler.cancel(glanceId)
            } catch (_: Throwable) {
                // 略過已失效或測試環境中的 widgetId
            }
        }
    }

    companion object {
        private val resizeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/**
 * 桌面快捷入帳確認橫幅自動收合排程器：
 * - 每次新入帳或復原都會立即取消前一次計時，不阻塞 Glance `ActionCallback` 序列佇列。
 */
internal object BookkeepingFeedbackDismissScheduler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingJobs = ConcurrentHashMap<Any, Job>()

    fun cancel(key: Any) {
        pendingJobs.remove(key)?.cancel()
    }

    fun schedule(
        key: Any,
        delayMs: Long,
        onDismiss: suspend () -> Unit
    ): Job {
        pendingJobs.remove(key)?.cancel()
        val job = scope.launch {
            delay(delayMs)
            try {
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 背景清理失敗時靜默忽略
            }
        }
        pendingJobs[key] = job
        job.invokeOnCompletion {
            pendingJobs.remove(key, job)
        }
        return job
    }
}

/**
 * 日常記帳小工具「重新整理」動作：清除過期確認橫幅並重新讀取本地 Room 快照。
 */
class RefreshBookkeepingWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            val appContext = context.applicationContext
            BookkeepingFeedbackDismissScheduler.cancel(glanceId)
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    BookkeepingWidgetStateKeys.clearFeedbackBanner(this)
                    this[BookkeepingWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
                }
            }
            DailyBookkeepingGlanceWidget().update(appContext, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 靜默吞掉避免干擾桌面程序
        }
    }
}

/**
 * 桌面「常用消費快捷模板一鍵入帳」動作：
 * 1. 直接在背景寫入本地 Room（已登入時同步 Firestore），使用者免開 App 即完成記帳。
 * 2. 在小工具內顯示短暫確認橫幅並附帶「復原」按鈕，8 秒後自動收合回快捷模板列。
 * 3. 同步刷新兩張小工具，確保今日花費、月預算、淨資產與原夢想儀表板數據完全一致。
 */
class LogQuickTemplateWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            val appContext = context.applicationContext
            val title = parameters[PARAM_TITLE]?.trim().orEmpty()
            val amount = parameters[PARAM_AMOUNT] ?: 0L
            if (title.isEmpty() || amount <= 0L) return

            val category = DailyExpenseCategory.normalizeForStorage(parameters[PARAM_CATEGORY])
            val subcategory = parameters[PARAM_SUBCATEGORY].orEmpty()
            val accountId = parameters[PARAM_ACCOUNT_ID].orEmpty()
            val paymentMethod = DailyPaymentMethod.entries
                .firstOrNull { it.name == parameters[PARAM_PAYMENT_METHOD] }
                ?: DailyPaymentMethod.CASH
            val bankName = parameters[PARAM_BANK_NAME].orEmpty()
            val tags = DailyTagNormalizer.decodeTagsJson(parameters[PARAM_TAGS_JSON])

            val template = DailyQuickTemplate(
                id = "widget_action",
                title = title,
                amount = amount,
                category = category,
                subcategory = subcategory,
                accountId = accountId,
                paymentMethod = paymentMethod,
                bankName = bankName,
                tags = tags
            )

            val saved = BookkeepingWidgetDataProvider.logQuickTemplateExpense(
                context = appContext,
                template = template
            )
            val banner = BookkeepingWidgetFeedbackBanner(
                expenseId = saved.id,
                title = saved.title,
                amount = saved.amount,
                loggedAtMillis = System.currentTimeMillis()
            )
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    BookkeepingWidgetStateKeys.writeFeedbackBanner(this, banner)
                }
            }
            // 同時刷新記帳小工具與原夢想儀表板小工具，確保所有數字即時同步
            DreamDashboardWidgetUpdater.updateAll(appContext)

            // 非阻塞 8 秒後自動收合確認橫幅（僅當尚未被更新的一鍵入帳覆蓋時清除）
            val capturedExpenseId = saved.id
            BookkeepingFeedbackDismissScheduler.schedule(
                key = glanceId,
                delayMs = AUTO_DISMISS_DELAY_MS
            ) {
                var cleared = false
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    val currentId = prefs[BookkeepingWidgetStateKeys.LAST_LOGGED_EXPENSE_ID]
                    if (currentId == capturedExpenseId) {
                        cleared = true
                        prefs.toMutablePreferences().apply {
                            BookkeepingWidgetStateKeys.clearFeedbackBanner(this)
                            this[BookkeepingWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
                        }
                    } else {
                        prefs
                    }
                }
                if (cleared) {
                    DailyBookkeepingGlanceWidget().update(appContext, glanceId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 背景入帳異常時靜默處理不崩潰桌面
        }
    }

    companion object {
        val PARAM_TITLE: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_title")
        val PARAM_AMOUNT: ActionParameters.Key<Long> = ActionParameters.Key("bk_tmpl_amount")
        val PARAM_CATEGORY: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_category")
        val PARAM_SUBCATEGORY: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_subcategory")
        val PARAM_ACCOUNT_ID: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_account_id")
        val PARAM_PAYMENT_METHOD: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_payment_method")
        val PARAM_BANK_NAME: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_bank_name")
        val PARAM_TAGS_JSON: ActionParameters.Key<String> = ActionParameters.Key("bk_tmpl_tags_json")
        private const val AUTO_DISMISS_DELAY_MS = 8_000L
    }
}

/**
 * 桌面「復原剛剛的一鍵快捷入帳」動作：
 * 立即刪除剛新增的支出紀錄、收合確認橫幅，並同步刷新兩張小工具。
 */
class UndoQuickTemplateWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            val appContext = context.applicationContext
            BookkeepingFeedbackDismissScheduler.cancel(glanceId)
            val expenseId = parameters[PARAM_EXPENSE_ID]?.trim().orEmpty()
            if (expenseId.isNotEmpty()) {
                BookkeepingWidgetDataProvider.undoLoggedExpense(appContext, expenseId)
            }
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    BookkeepingWidgetStateKeys.clearFeedbackBanner(this)
                    this[BookkeepingWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
                }
            }
            DreamDashboardWidgetUpdater.updateAll(appContext)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 靜默吞掉避免干擾桌面程序
        }
    }

    companion object {
        val PARAM_EXPENSE_ID: ActionParameters.Key<String> = ActionParameters.Key("bk_undo_expense_id")
    }
}

/**
 * 統一管理「日常記帳快手」小工具的刷新、單卡客製設定寫入、預設模板與一鍵釘選請求。
 */
object DailyBookkeepingWidgetUpdater {

    private val updateMutex = Mutex()

    /**
     * 刷新桌面上所有已擺放的「日常記帳快手」小工具。
     */
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        updateMutex.withLock {
            try {
                val manager = GlanceAppWidgetManager(appContext)
                val glanceIds = manager.getGlanceIds(DailyBookkeepingGlanceWidget::class.java)
                if (glanceIds.isEmpty()) return
                val widget = DailyBookkeepingGlanceWidget()
                val revision = System.currentTimeMillis()
                for (glanceId in glanceIds) {
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[BookkeepingWidgetStateKeys.REFRESH_REVISION] = revision
                        }
                    }
                    widget.update(appContext, glanceId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 無桌面小工具或測試環境無 AppWidgetManager 時安全略過
            }
        }
    }

    /**
     * 讀取指定 appWidgetId 的既有顯示設定；若尚未客製則繼承工具箱預設模板。
     */
    suspend fun loadConfigForWidget(context: Context, appWidgetId: Int): BookkeepingWidgetDisplayConfig {
        val appContext = context.applicationContext
        val defaultConfig = PreferencesRepository(appContext).loadDefaultBookkeepingWidgetConfig()
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return defaultConfig
        return try {
            val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
            val prefs = getAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId)
            BookkeepingWidgetStateKeys.readDisplayConfig(prefs, fallbackDefault = defaultConfig)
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
        config: BookkeepingWidgetDisplayConfig
    ) {
        val appContext = context.applicationContext
        val safeConfig = config.ensureAtLeastOneSectionEnabled()
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        try {
            val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    BookkeepingWidgetStateKeys.writeDisplayConfig(this, safeConfig)
                }
            }
            DailyBookkeepingGlanceWidget().update(appContext, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 略過無效 widgetId
        }
    }

    /**
     * 更新工具箱「日常記帳快手」預設模板；若 `applyToAllExisting` 為 true，一併套用至現有所有記帳小工具。
     */
    suspend fun saveDefaultTemplate(
        context: Context,
        config: BookkeepingWidgetDisplayConfig,
        applyToAllExisting: Boolean
    ) {
        val appContext = context.applicationContext
        val safeConfig = config.ensureAtLeastOneSectionEnabled()
        PreferencesRepository(appContext).saveDefaultBookkeepingWidgetConfig(safeConfig)
        try {
            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(DailyBookkeepingGlanceWidget::class.java)
            val widget = DailyBookkeepingGlanceWidget()
            for (glanceId in glanceIds) {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        if (applyToAllExisting) {
                            BookkeepingWidgetStateKeys.writeDisplayConfig(this, safeConfig)
                        } else {
                            this[BookkeepingWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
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
     * 呼叫 Android 原生釘選對話框，將「日常記帳快手」小工具一鍵釘選到使用者主畫面。
     */
    suspend fun requestPinWidget(context: Context): Boolean {
        return try {
            GlanceAppWidgetManager(context).requestPinGlanceAppWidget(
                receiver = DailyBookkeepingWidgetReceiver::class.java,
                preview = DailyBookkeepingGlanceWidget(),
                previewState = DpSize(250.dp, 130.dp)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }
}
