package io.github.bojiunwang.dreambar.widget

import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import org.json.JSONObject

/**
 * 檔案層級：Widget / 日常記帳快手桌面小工具領域模型與狀態鍵層
 * 套用模式：Value Object Pattern + Per-Widget Preferences Adapter
 * 原生 API：Jetpack DataStore Preferences
 *
 * 為什麼這樣設計（Why）：
 * 1. 將第二種獨立「日常記帳快手」小工具的顯示開關、快照聚合與單卡即時狀態獨立建模，
 *    避免與「夢想進度儀表板」小工具互相耦合或污染原有設定欄位。
 * 2. 內建 `ensureAtLeastOneSectionEnabled()` 防呆，確保使用者關閉所有項目時仍保留
 *    「今日花費與預算進度」，不會出現空卡片。
 * 3. 保存 `LAST_LOGGED_*` 瞬態欄位，讓使用者在桌面一鍵點擊常用消費模板入帳後，
 *    立即呈現「已入帳 · 復原」橫幅並支援於桌面直接撤銷誤觸紀錄。
 */
@Immutable
data class BookkeepingWidgetDisplayConfig(
    val showTodayAndBudget: Boolean = true,
    val showCashflowSummary: Boolean = true,
    val showNetAssetsAndCards: Boolean = true,
    val showCategoryAlerts: Boolean = true,
    val showRecentExpenses: Boolean = true,
    val showQuickTemplates: Boolean = true,
    val showQuickActions: Boolean = true,
    val followAppTheme: Boolean = false
) {
    /**
     * 計算目前已啟用的主要內容區塊數量（不含頂部快捷鈕與主題開關），用於防止關光全部卡片。
     */
    val enabledContentSectionCount: Int
        get() = listOf(
            showTodayAndBudget,
            showCashflowSummary,
            showNetAssetsAndCards,
            showCategoryAlerts,
            showRecentExpenses,
            showQuickTemplates
        ).count { it }

    /**
     * 確保至少保留 1 個內容區塊開啟；若全數關閉則自動回啟「今日花費與預算」。
     */
    fun ensureAtLeastOneSectionEnabled(): BookkeepingWidgetDisplayConfig =
        if (enabledContentSectionCount == 0) copy(showTodayAndBudget = true) else this

    fun toJsonString(): String = JSONObject().apply {
        put("showTodayAndBudget", showTodayAndBudget)
        put("showCashflowSummary", showCashflowSummary)
        put("showNetAssetsAndCards", showNetAssetsAndCards)
        put("showCategoryAlerts", showCategoryAlerts)
        put("showRecentExpenses", showRecentExpenses)
        put("showQuickTemplates", showQuickTemplates)
        put("showQuickActions", showQuickActions)
        put("followAppTheme", followAppTheme)
    }.toString()

    companion object {
        val DEFAULT = BookkeepingWidgetDisplayConfig()

        fun fromJsonString(raw: String?): BookkeepingWidgetDisplayConfig {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val obj = JSONObject(raw)
                BookkeepingWidgetDisplayConfig(
                    showTodayAndBudget = obj.optBoolean("showTodayAndBudget", true),
                    showCashflowSummary = obj.optBoolean("showCashflowSummary", true),
                    showNetAssetsAndCards = obj.optBoolean("showNetAssetsAndCards", true),
                    showCategoryAlerts = obj.optBoolean("showCategoryAlerts", true),
                    showRecentExpenses = obj.optBoolean("showRecentExpenses", true),
                    showQuickTemplates = obj.optBoolean("showQuickTemplates", true),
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
 * 桌面一鍵快捷入帳後的短暫確認與復原橫幅狀態。
 */
@Immutable
data class BookkeepingWidgetFeedbackBanner(
    val expenseId: String,
    val title: String,
    val amount: Long,
    val loggedAtMillis: Long
) {
    fun isStillValid(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expenseId.isNotBlank() &&
            title.isNotBlank() &&
            amount > 0L &&
            (nowMillis - loggedAtMillis) in 0L..FEEDBACK_TTL_MS

    companion object {
        const val FEEDBACK_TTL_MS = 12_000L
    }
}

/**
 * 每張「日常記帳快手」小工具獨立儲存在 Glance Preferences 中的狀態鍵。
 */
object BookkeepingWidgetStateKeys {
    val CONFIG_INITIALIZED = booleanPreferencesKey("bk_widget_config_initialized")
    val SHOW_TODAY_AND_BUDGET = booleanPreferencesKey("bk_widget_show_today_budget")
    val SHOW_CASHFLOW_SUMMARY = booleanPreferencesKey("bk_widget_show_cashflow")
    val SHOW_NET_ASSETS_AND_CARDS = booleanPreferencesKey("bk_widget_show_net_assets_cards")
    val SHOW_CATEGORY_ALERTS = booleanPreferencesKey("bk_widget_show_category_alerts")
    val SHOW_RECENT_EXPENSES = booleanPreferencesKey("bk_widget_show_recent_expenses")
    val SHOW_QUICK_TEMPLATES = booleanPreferencesKey("bk_widget_show_quick_templates")
    val SHOW_QUICK_ACTIONS = booleanPreferencesKey("bk_widget_show_quick_actions")
    val FOLLOW_APP_THEME = booleanPreferencesKey("bk_widget_follow_app_theme")
    val REFRESH_REVISION = longPreferencesKey("bk_widget_refresh_revision")
    val WIDGET_WIDTH_DP = intPreferencesKey("bk_widget_width_dp")
    val WIDGET_HEIGHT_DP = intPreferencesKey("bk_widget_height_dp")
    val LAST_LOGGED_EXPENSE_ID = stringPreferencesKey("bk_widget_last_logged_expense_id")
    val LAST_LOGGED_TITLE = stringPreferencesKey("bk_widget_last_logged_title")
    val LAST_LOGGED_AMOUNT = longPreferencesKey("bk_widget_last_logged_amount")
    val LAST_LOGGED_TIMESTAMP_MS = longPreferencesKey("bk_widget_last_logged_ts")

    fun readDisplayConfig(
        prefs: Preferences,
        fallbackDefault: BookkeepingWidgetDisplayConfig
    ): BookkeepingWidgetDisplayConfig {
        if (prefs[CONFIG_INITIALIZED] != true) {
            return fallbackDefault.ensureAtLeastOneSectionEnabled()
        }
        return BookkeepingWidgetDisplayConfig(
            showTodayAndBudget = prefs[SHOW_TODAY_AND_BUDGET] ?: fallbackDefault.showTodayAndBudget,
            showCashflowSummary = prefs[SHOW_CASHFLOW_SUMMARY] ?: fallbackDefault.showCashflowSummary,
            showNetAssetsAndCards = prefs[SHOW_NET_ASSETS_AND_CARDS] ?: fallbackDefault.showNetAssetsAndCards,
            showCategoryAlerts = prefs[SHOW_CATEGORY_ALERTS] ?: fallbackDefault.showCategoryAlerts,
            showRecentExpenses = prefs[SHOW_RECENT_EXPENSES] ?: fallbackDefault.showRecentExpenses,
            showQuickTemplates = prefs[SHOW_QUICK_TEMPLATES] ?: fallbackDefault.showQuickTemplates,
            showQuickActions = prefs[SHOW_QUICK_ACTIONS] ?: fallbackDefault.showQuickActions,
            followAppTheme = prefs[FOLLOW_APP_THEME] ?: fallbackDefault.followAppTheme
        ).ensureAtLeastOneSectionEnabled()
    }

    fun writeDisplayConfig(
        prefs: MutablePreferences,
        config: BookkeepingWidgetDisplayConfig
    ) {
        val safe = config.ensureAtLeastOneSectionEnabled()
        prefs[CONFIG_INITIALIZED] = true
        prefs[SHOW_TODAY_AND_BUDGET] = safe.showTodayAndBudget
        prefs[SHOW_CASHFLOW_SUMMARY] = safe.showCashflowSummary
        prefs[SHOW_NET_ASSETS_AND_CARDS] = safe.showNetAssetsAndCards
        prefs[SHOW_CATEGORY_ALERTS] = safe.showCategoryAlerts
        prefs[SHOW_RECENT_EXPENSES] = safe.showRecentExpenses
        prefs[SHOW_QUICK_TEMPLATES] = safe.showQuickTemplates
        prefs[SHOW_QUICK_ACTIONS] = safe.showQuickActions
        prefs[FOLLOW_APP_THEME] = safe.followAppTheme
        prefs[REFRESH_REVISION] = System.currentTimeMillis()
    }

    fun readFeedbackBanner(
        prefs: Preferences,
        nowMillis: Long = System.currentTimeMillis()
    ): BookkeepingWidgetFeedbackBanner? {
        val id = prefs[LAST_LOGGED_EXPENSE_ID].orEmpty()
        val title = prefs[LAST_LOGGED_TITLE].orEmpty()
        val amount = prefs[LAST_LOGGED_AMOUNT] ?: 0L
        val ts = prefs[LAST_LOGGED_TIMESTAMP_MS] ?: 0L
        if (id.isBlank() || title.isBlank() || amount <= 0L) return null
        val banner = BookkeepingWidgetFeedbackBanner(
            expenseId = id,
            title = title,
            amount = amount,
            loggedAtMillis = ts
        )
        return if (banner.isStillValid(nowMillis)) banner else null
    }

    fun writeFeedbackBanner(
        prefs: MutablePreferences,
        banner: BookkeepingWidgetFeedbackBanner
    ) {
        prefs[LAST_LOGGED_EXPENSE_ID] = banner.expenseId
        prefs[LAST_LOGGED_TITLE] = banner.title
        prefs[LAST_LOGGED_AMOUNT] = banner.amount
        prefs[LAST_LOGGED_TIMESTAMP_MS] = banner.loggedAtMillis
        prefs[REFRESH_REVISION] = System.currentTimeMillis()
    }

    fun clearFeedbackBanner(prefs: MutablePreferences) {
        prefs.remove(LAST_LOGGED_EXPENSE_ID)
        prefs.remove(LAST_LOGGED_TITLE)
        prefs.remove(LAST_LOGGED_AMOUNT)
        prefs.remove(LAST_LOGGED_TIMESTAMP_MS)
    }
}

@Immutable
data class BookkeepingWidgetCreditCardItem(
    val accountId: String,
    val displayName: String,
    val unpaidBalance: Long
)

@Immutable
data class BookkeepingWidgetCategoryAlert(
    val categoryKey: String,
    val displayLabel: String,
    val budgetAmount: Long,
    val spentAmount: Long,
    val usageRatio: Float,
    val status: DailyBudgetStatus,
    val overAmount: Long
)

@Immutable
data class BookkeepingWidgetRecentItem(
    val id: String,
    val title: String,
    val categoryLabel: String,
    val accountOrMethodLabel: String,
    val dateShort: String,
    val amount: Long
)

/**
 * 「日常記帳快手」小工具完整快照（由純 Kotlin [BookkeepingWidgetDataProvider.buildSnapshot] 產出）。
 */
@Immutable
data class BookkeepingWidgetSnapshot(
    val todayTotal: Long = 0L,
    val todayCount: Int = 0,
    val monthTotal: Long = 0L,
    val monthExpenseCount: Int = 0,
    val monthIncomeTotal: Long = 0L,
    val monthNetBalance: Long = 0L,
    val monthlyBudget: Long? = null,
    val budgetUsageRatio: Float = 0f,
    val budgetStatus: DailyBudgetStatus = DailyBudgetStatus.UNSET,
    val remainingBudget: Long = 0L,
    val overBudgetAmount: Long = 0L,
    val suggestedDailyAllowance: Long? = null,
    val totalNetAssets: Long = 0L,
    val totalAssetBalance: Long = 0L,
    val totalCreditCardDebt: Long = 0L,
    val unpaidCreditCards: List<BookkeepingWidgetCreditCardItem> = emptyList(),
    val categoryAlerts: List<BookkeepingWidgetCategoryAlert> = emptyList(),
    val quickTemplates: List<DailyQuickTemplate> = emptyList(),
    val recentExpenses: List<BookkeepingWidgetRecentItem> = emptyList(),
    val hasAnyRecord: Boolean = false,
    val updatedTimeText: String = ""
)
