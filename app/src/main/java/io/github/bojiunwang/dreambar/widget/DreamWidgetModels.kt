package io.github.bojiunwang.dreambar.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import io.github.bojiunwang.dreambar.MainActivity
import org.json.JSONObject

/**
 * 檔案層級：Widget / 桌面小工具領域狀態與 Deep Link 契約層
 * 套用模式：Value Object + Command Intent Contract + Per-Widget Preferences Adapter
 * 原生 API：Jetpack DataStore Preferences、Android Intent Deep Link
 *
 * 為什麼這樣設計（Why）：
 * 1. `DreamWidgetDisplayConfig` 將每張桌面小工具可自訂的顯示模組封裝成不可變資料物件，
 *    並內建 `ensureAtLeastOneSectionEnabled()` 防呆，避免使用者關光所有區塊造成空白卡片。
 * 2. 同時提供 JSON 序列化（供工具箱預設模板持久化）與 Glance Preferences 轉換（供每張小工具依 GlanceId 獨立設定），
 *    讓使用者可在桌面擺放多張不同用途的夢想儀表板小工具而互不干擾。
 */
@Immutable
data class DreamWidgetDisplayConfig(
    val showMonthlyDue: Boolean = true,
    val showRemainingDebt: Boolean = true,
    val showProgressBar: Boolean = true,
    val showEstimatedPayoff: Boolean = true,
    val showNextMonthFreed: Boolean = false,
    val showBankSummary: Boolean = true,
    val showDailyExpenses: Boolean = false,
    val includeMortgages: Boolean = false,
    val showQuickActions: Boolean = true,
    val followAppTheme: Boolean = false
) {
    /**
     * 計算目前已啟用的主要內容區塊數（不含口徑開關與頂部快捷鈕），
     * 用於設定畫面防止使用者關閉最後一個顯示項目。
     */
    val enabledContentSectionCount: Int
        get() = listOf(
            showMonthlyDue,
            showRemainingDebt,
            showProgressBar,
            showEstimatedPayoff,
            showNextMonthFreed,
            showBankSummary,
            showDailyExpenses
        ).count { it }

    /**
     * 確保至少保留一個主要內容區塊開啟；若全部關閉則自動回啟「本月應繳」。
     */
    fun ensureAtLeastOneSectionEnabled(): DreamWidgetDisplayConfig =
        if (enabledContentSectionCount == 0) copy(showMonthlyDue = true) else this

    fun toJsonString(): String = JSONObject().apply {
        put("showMonthlyDue", showMonthlyDue)
        put("showRemainingDebt", showRemainingDebt)
        put("showProgressBar", showProgressBar)
        put("showEstimatedPayoff", showEstimatedPayoff)
        put("showNextMonthFreed", showNextMonthFreed)
        put("showBankSummary", showBankSummary)
        put("showDailyExpenses", showDailyExpenses)
        put("includeMortgages", includeMortgages)
        put("showQuickActions", showQuickActions)
        put("followAppTheme", followAppTheme)
    }.toString()

    companion object {
        val DEFAULT = DreamWidgetDisplayConfig()

        fun fromJsonString(raw: String?): DreamWidgetDisplayConfig {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val obj = JSONObject(raw)
                DreamWidgetDisplayConfig(
                    showMonthlyDue = obj.optBoolean("showMonthlyDue", true),
                    showRemainingDebt = obj.optBoolean("showRemainingDebt", true),
                    showProgressBar = obj.optBoolean("showProgressBar", true),
                    showEstimatedPayoff = obj.optBoolean("showEstimatedPayoff", true),
                    showNextMonthFreed = obj.optBoolean("showNextMonthFreed", false),
                    showBankSummary = obj.optBoolean("showBankSummary", true),
                    showDailyExpenses = obj.optBoolean("showDailyExpenses", false),
                    includeMortgages = obj.optBoolean("includeMortgages", false),
                    showQuickActions = obj.optBoolean("showQuickActions", true),
                    followAppTheme = obj.optBoolean("followAppTheme", false)
                ).ensureAtLeastOneSectionEnabled()
            } catch (_: Throwable) {
                DEFAULT
            }
        }
    }
}

/**
 * 儲存於各別 GlanceId 的 Preferences Key 定義：
 * 額外保存 `CONFIG_INITIALIZED` 以分辨「剛新增尚未自訂（繼承工具箱預設模板）」與「已由使用者獨立客製」的小工具。
 */
object DreamWidgetStateKeys {
    val CONFIG_INITIALIZED = booleanPreferencesKey("dream_widget_config_initialized")
    val SHOW_MONTHLY_DUE = booleanPreferencesKey("dream_widget_show_monthly_due")
    val SHOW_REMAINING_DEBT = booleanPreferencesKey("dream_widget_show_remaining_debt")
    val SHOW_PROGRESS_BAR = booleanPreferencesKey("dream_widget_show_progress_bar")
    val SHOW_ESTIMATED_PAYOFF = booleanPreferencesKey("dream_widget_show_estimated_payoff")
    val SHOW_NEXT_MONTH_FREED = booleanPreferencesKey("dream_widget_show_next_month_freed")
    val SHOW_BANK_SUMMARY = booleanPreferencesKey("dream_widget_show_bank_summary")
    val SHOW_DAILY_EXPENSES = booleanPreferencesKey("dream_widget_show_daily_expenses")
    val INCLUDE_MORTGAGES = booleanPreferencesKey("dream_widget_include_mortgages")
    val SHOW_QUICK_ACTIONS = booleanPreferencesKey("dream_widget_show_quick_actions")
    val FOLLOW_APP_THEME = booleanPreferencesKey("dream_widget_follow_app_theme")
    val REFRESH_REVISION = longPreferencesKey("dream_widget_refresh_revision")
    val SPRITE_ACTION_INDEX = intPreferencesKey("dream_widget_sprite_action_index")
    val SPRITE_LANE_INDEX = intPreferencesKey("dream_widget_sprite_lane_index")
    val SPRITE_FACING_RIGHT = booleanPreferencesKey("dream_widget_sprite_facing_right")
    val SPRITE_POKE_COUNT = intPreferencesKey("dream_widget_sprite_poke_count")
    val WIDGET_WIDTH_DP = intPreferencesKey("dream_widget_width_dp")
    val WIDGET_HEIGHT_DP = intPreferencesKey("dream_widget_height_dp")

    fun readDisplayConfig(
        prefs: Preferences,
        fallbackDefault: DreamWidgetDisplayConfig
    ): DreamWidgetDisplayConfig {
        if (prefs[CONFIG_INITIALIZED] != true) {
            return fallbackDefault.ensureAtLeastOneSectionEnabled()
        }
        return DreamWidgetDisplayConfig(
            showMonthlyDue = prefs[SHOW_MONTHLY_DUE] ?: fallbackDefault.showMonthlyDue,
            showRemainingDebt = prefs[SHOW_REMAINING_DEBT] ?: fallbackDefault.showRemainingDebt,
            showProgressBar = prefs[SHOW_PROGRESS_BAR] ?: fallbackDefault.showProgressBar,
            showEstimatedPayoff = prefs[SHOW_ESTIMATED_PAYOFF] ?: fallbackDefault.showEstimatedPayoff,
            showNextMonthFreed = prefs[SHOW_NEXT_MONTH_FREED] ?: fallbackDefault.showNextMonthFreed,
            showBankSummary = prefs[SHOW_BANK_SUMMARY] ?: fallbackDefault.showBankSummary,
            showDailyExpenses = prefs[SHOW_DAILY_EXPENSES] ?: fallbackDefault.showDailyExpenses,
            includeMortgages = prefs[INCLUDE_MORTGAGES] ?: fallbackDefault.includeMortgages,
            showQuickActions = prefs[SHOW_QUICK_ACTIONS] ?: fallbackDefault.showQuickActions,
            followAppTheme = prefs[FOLLOW_APP_THEME] ?: fallbackDefault.followAppTheme
        ).ensureAtLeastOneSectionEnabled()
    }

    fun writeDisplayConfig(
        prefs: MutablePreferences,
        config: DreamWidgetDisplayConfig
    ) {
        val safe = config.ensureAtLeastOneSectionEnabled()
        prefs[CONFIG_INITIALIZED] = true
        prefs[SHOW_MONTHLY_DUE] = safe.showMonthlyDue
        prefs[SHOW_REMAINING_DEBT] = safe.showRemainingDebt
        prefs[SHOW_PROGRESS_BAR] = safe.showProgressBar
        prefs[SHOW_ESTIMATED_PAYOFF] = safe.showEstimatedPayoff
        prefs[SHOW_NEXT_MONTH_FREED] = safe.showNextMonthFreed
        prefs[SHOW_BANK_SUMMARY] = safe.showBankSummary
        prefs[SHOW_DAILY_EXPENSES] = safe.showDailyExpenses
        prefs[INCLUDE_MORTGAGES] = safe.includeMortgages
        prefs[SHOW_QUICK_ACTIONS] = safe.showQuickActions
        prefs[FOLLOW_APP_THEME] = safe.followAppTheme
        prefs[REFRESH_REVISION] = System.currentTimeMillis()
    }

    fun readSpriteState(prefs: Preferences): DreamWidgetSpriteState {
        val actionIndex = prefs[SPRITE_ACTION_INDEX] ?: DreamWidgetSpriteState.DEFAULT.action.ordinal
        val lane = (prefs[SPRITE_LANE_INDEX] ?: DreamWidgetSpriteState.DEFAULT.laneIndex)
            .coerceIn(0, DreamWidgetSpriteState.LANE_COUNT - 1)
        val facingRight = prefs[SPRITE_FACING_RIGHT] ?: DreamWidgetSpriteState.DEFAULT.facingRight
        val pokeCount = prefs[SPRITE_POKE_COUNT] ?: 0
        return DreamWidgetSpriteState(
            action = WidgetSpriteAction.fromIndex(actionIndex),
            laneIndex = lane,
            facingRight = facingRight,
            pokeCount = pokeCount
        )
    }

    fun writeSpriteState(
        prefs: MutablePreferences,
        spriteState: DreamWidgetSpriteState
    ) {
        prefs[SPRITE_ACTION_INDEX] = spriteState.action.ordinal
        prefs[SPRITE_LANE_INDEX] = spriteState.laneIndex.coerceIn(0, DreamWidgetSpriteState.LANE_COUNT - 1)
        prefs[SPRITE_FACING_RIGHT] = spriteState.facingRight
        prefs[SPRITE_POKE_COUNT] = spriteState.pokeCount
        prefs[REFRESH_REVISION] = System.currentTimeMillis()
    }
}

@Immutable
data class DreamWidgetBankItem(
    val bankName: String,
    val paymentDueDay: Int?,
    val monthlyDue: Long,
    val remainingTotal: Long,
    val activeCount: Int
)

@Immutable
data class DreamWidgetSnapshot(
    val monthlyDueTotal: Long = 0L,
    val remainingDebtTotal: Long = 0L,
    val overallProgress: Float = 0f,
    val estimatedPayoffMonth: String? = null,
    val nextMonthFreedAmount: Long = 0L,
    val activeCount: Int = 0,
    val paidOffCount: Int = 0,
    val upcomingBanks: List<DreamWidgetBankItem> = emptyList(),
    val dailyMonthTotal: Long = 0L,
    val dailyMonthlyBudget: Long? = null,
    val dailyBudgetUsageRatio: Float = 0f,
    val dailyExpenseCount: Int = 0,
    val hasAnyRecord: Boolean = false,
    val isAllPaidOff: Boolean = false,
    val updatedTimeText: String = ""
)

/**
 * 桌面小工具啟動主 App 的 Deep Link Intent 契約。
 */
enum class DreamWidgetLaunchAction {
    OPEN_DASHBOARD,
    QUICK_ADD_INSTALLMENT,
    OPEN_DAILY_EXPENSES,
    QUICK_ADD_DAILY_EXPENSE,
    SCAN_TAIWAN_INVOICE,
    QUICK_ADD_TRANSFER,
    IMPORT_PDF_STATEMENT
}

object DreamWidgetIntentContract {
    const val EXTRA_WIDGET_ACTION = "io.github.bojiunwang.dreambar.EXTRA_WIDGET_ACTION"
    const val ACTION_VALUE_DASHBOARD = "open_dashboard"
    const val ACTION_VALUE_QUICK_ADD = "quick_add_installment"
    const val ACTION_VALUE_DAILY_EXPENSES = "open_daily_expenses"
    const val ACTION_VALUE_QUICK_ADD_DAILY = "quick_add_daily_expense"
    const val ACTION_VALUE_SCAN_INVOICE = "scan_taiwan_invoice"
    const val ACTION_VALUE_QUICK_TRANSFER = "quick_add_transfer"
    const val ACTION_VALUE_IMPORT_STATEMENT = "import_pdf_statement"

    fun createDashboardIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_DASHBOARD"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_DASHBOARD)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createQuickAddIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_QUICK_ADD"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_QUICK_ADD)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createDailyExpensesIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_DAILY_EXPENSES"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_DAILY_EXPENSES)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createQuickAddDailyExpenseIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_QUICK_ADD_DAILY"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_QUICK_ADD_DAILY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createScanInvoiceIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_SCAN_INVOICE"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_SCAN_INVOICE)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createQuickTransferIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_QUICK_TRANSFER"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_QUICK_TRANSFER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createImportStatementIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = "io.github.bojiunwang.dreambar.action.WIDGET_IMPORT_STATEMENT"
            putExtra(EXTRA_WIDGET_ACTION, ACTION_VALUE_IMPORT_STATEMENT)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun parseAction(intent: Intent?): DreamWidgetLaunchAction? {
        return when (intent?.getStringExtra(EXTRA_WIDGET_ACTION)) {
            ACTION_VALUE_DASHBOARD -> DreamWidgetLaunchAction.OPEN_DASHBOARD
            ACTION_VALUE_QUICK_ADD -> DreamWidgetLaunchAction.QUICK_ADD_INSTALLMENT
            ACTION_VALUE_DAILY_EXPENSES -> DreamWidgetLaunchAction.OPEN_DAILY_EXPENSES
            ACTION_VALUE_QUICK_ADD_DAILY -> DreamWidgetLaunchAction.QUICK_ADD_DAILY_EXPENSE
            ACTION_VALUE_SCAN_INVOICE -> DreamWidgetLaunchAction.SCAN_TAIWAN_INVOICE
            ACTION_VALUE_QUICK_TRANSFER -> DreamWidgetLaunchAction.QUICK_ADD_TRANSFER
            ACTION_VALUE_IMPORT_STATEMENT -> DreamWidgetLaunchAction.IMPORT_PDF_STATEMENT
            else -> null
        }
    }
}
