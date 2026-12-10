package io.github.bojiunwang.dreambar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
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
import kotlinx.coroutines.CancellationException

/**
 * 檔案層級：Widget / 桌面小工具 Receiver、即時刷新 ActionCallback 與更新門面
 * 套用模式：Facade Pattern + Command Pattern (`ActionCallback`)
 * 原生 API：GlanceAppWidgetReceiver、GlanceAppWidgetManager、requestPinGlanceAppWidget
 *
 * 為什麼這樣設計（Why）：
 * 1. `RefreshDreamWidgetAction` 嚴格採用零參數公開建構子並搭配 ProGuard `-keep`，確保 Release R8 混淆後點擊重新整理不會拋出 `NoSuchMethodException`。
 * 2. `DreamDashboardWidgetUpdater` 封裝所有小工具生命週期更新與釘選流程，讓 Repository、ViewModel、設定頁與工具箱都能安全觸發而不耦合 Glance 內部實作。
 */
class DreamDashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DreamDashboardGlanceWidget()
}

/**
 * 桌面小工具頂部「重新整理」按鈕動作：
 * 推升該小工具的 `REFRESH_REVISION` 狀態並立即呼叫 `update()` 重讀本地 Room 資料與重繪畫面。
 */
class RefreshDreamWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[DreamWidgetStateKeys.REFRESH_REVISION] = System.currentTimeMillis()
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
 * 統一管理所有夢想儀表板桌面小工具的刷新、單卡設定寫入與一鍵釘選請求。
 */
object DreamDashboardWidgetUpdater {

    /**
     * 刷新桌面上所有已擺放的夢想儀表板小工具（例如帳本新增／編輯／刪除／雲端同步／切換帳號後）。
     */
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        try {
            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(DreamDashboardGlanceWidget::class.java)
            if (glanceIds.isEmpty()) return
            val widget = DreamDashboardGlanceWidget()
            val revision = System.currentTimeMillis()
            for (glanceId in glanceIds) {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[DreamWidgetStateKeys.REFRESH_REVISION] = revision
                    }
                }
                widget.update(appContext, glanceId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 無桌面小工具或測試環境無 AppWidgetManager 服務時安全略過
        }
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
