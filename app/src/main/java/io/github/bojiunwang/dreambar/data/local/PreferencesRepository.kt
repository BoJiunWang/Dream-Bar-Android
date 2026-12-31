package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailySpritePool
import io.github.bojiunwang.dreambar.domain.model.DailySpriteWhisper
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteStyleGuard
import io.github.bojiunwang.dreambar.domain.engine.StyleValidationResult
import io.github.bojiunwang.dreambar.domain.model.BibleVerseHistoryStore
import io.github.bojiunwang.dreambar.domain.model.SpriteDailyPoolStore
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.DreamWidgetDisplayConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * 檔案層級：Data / Jetpack DataStore 偏好設定儲存層
 * 套用模式：Repository Pattern
 * 原生 API：Jetpack DataStore Preferences
 *
 * 為什麼這樣設計（Why）：
 * 以非同步型別安全的 DataStore 取代傳統 SharedPreferences，
 * 儲存主題模式（淺色／深色／跟隨系統）、介面語言（繁中／英文）、全域提醒開關與使用者自訂消費分類清單。
 */
private const val MAX_PERSISTED_DAILY_WHISPERS = 50

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "installment_ledger_prefs"
)

class PreferencesRepository(private val context: Context) :
    SpriteDailyPoolStore,
    BibleVerseHistoryStore {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val LATIN_FONT = stringPreferencesKey("latin_font_option")
        val CJK_FONT = stringPreferencesKey("cjk_font_option")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val GLOBAL_REMINDER = booleanPreferencesKey("global_reminder_enabled")
        val REMINDER_LEAD_DAYS = stringPreferencesKey("reminder_lead_days")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val CUSTOM_CATEGORIES_JSON = stringPreferencesKey("custom_categories_json")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val INCLUDE_MORTGAGES_IN_DASHBOARD = booleanPreferencesKey("include_mortgages_in_dashboard")
        val INCLUDE_DONATIONS_IN_DASHBOARD = booleanPreferencesKey("include_donations_in_dashboard")
        val INCLUDE_DAILY_EXPENSES_IN_DASHBOARD = booleanPreferencesKey("include_daily_expenses_in_dashboard")
        val MONTHLY_DAILY_BUDGET = longPreferencesKey("monthly_daily_budget")
        val CUSTOM_EXPENSE_CATEGORIES_JSON = stringPreferencesKey("custom_expense_categories_json")
        val CUSTOM_INCOME_CATEGORIES_JSON = stringPreferencesKey("custom_income_categories_json")
        val INCLUDE_BONUS_IN_BURDEN_RATIO = booleanPreferencesKey("include_bonus_in_burden_ratio")
        val DREAM_SPRITE_ENABLED = booleanPreferencesKey("dream_sprite_enabled")
        val SPRITE_VOICE_STYLE = stringPreferencesKey("sprite_voice_style")
        val CUSTOM_SPRITE_STYLE_NOTE = stringPreferencesKey("custom_sprite_style_note")
        val SPRITE_DAILY_POOL_JSON = stringPreferencesKey("sprite_daily_pool_json")
        val SPRITE_USED_BIBLE_VERSES_JSON = stringPreferencesKey("sprite_used_bible_verses_json")
        val WIDGET_DEFAULT_CONFIG_JSON = stringPreferencesKey("widget_default_config_json")
        val BOOKKEEPING_WIDGET_DEFAULT_CONFIG_JSON = stringPreferencesKey("bookkeeping_widget_default_config_json")
        val LAST_DAILY_ACCOUNT_ID = stringPreferencesKey("last_daily_account_id")
        val LAST_DAILY_PAYMENT_METHOD = stringPreferencesKey("last_daily_payment_method")
        val LAST_DAILY_PAYMENT_BANK_NAME = stringPreferencesKey("last_daily_payment_bank_name")
        val CATEGORY_BUDGETS_JSON = stringPreferencesKey("category_budgets_json")
        val CUSTOM_SUBCATEGORIES_JSON = stringPreferencesKey("custom_subcategories_json")
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val STATEMENT_RULES_CLOUD_SYNC_ENABLED = booleanPreferencesKey("statement_rules_cloud_sync_enabled")
        val DISMISSED_UNCONFIGURED_BANK_KEYS_JSON = stringPreferencesKey("dismissed_unconfigured_bank_keys_json")
        val FIXED_INCOME_DATE_OVERRIDES_JSON = stringPreferencesKey("fixed_income_date_overrides_json")
        val SCHEDULED_BILL_OVERRIDES_JSON = stringPreferencesKey("scheduled_bill_overrides_json")
        val AUTO_BILL_DEDUCTION_BASELINE_MONTH = stringPreferencesKey("auto_bill_deduction_baseline_month")
    }

    val preferencesFlow: Flow<AppPreferences> = context.appPreferencesDataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
            ?: ThemeMode.SYSTEM
        val dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false
        val latinFont = LatinFontOption.entries.firstOrNull { it.name == prefs[Keys.LATIN_FONT] }
            ?: LatinFontOption.INTER
        val cjkFont = CjkFontOption.entries.firstOrNull { it.name == prefs[Keys.CJK_FONT] }
            ?: CjkFontOption.NOTO_SANS_TC
        val language = prefs[Keys.LANGUAGE_TAG]?.let { AppLanguage.fromTag(it) }
            ?: LocaleHelper.getSavedLanguage(context)
        val reminder = prefs[Keys.GLOBAL_REMINDER] ?: true
        val reminderLeadDays = decodeReminderLeadDays(prefs[Keys.REMINDER_LEAD_DAYS])
        val reminderHour = (prefs[Keys.REMINDER_HOUR] ?: 9).coerceIn(0, 23)
        val reminderMinute = (prefs[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59)
        val customCategories = decodeCategories(prefs[Keys.CUSTOM_CATEGORIES_JSON])
        val autoCheck = prefs[Keys.AUTO_CHECK_UPDATES] ?: true
        val includeMortgages = prefs[Keys.INCLUDE_MORTGAGES_IN_DASHBOARD] ?: false
        val includeDonations = prefs[Keys.INCLUDE_DONATIONS_IN_DASHBOARD] ?: false
        val includeDailyExpenses = prefs[Keys.INCLUDE_DAILY_EXPENSES_IN_DASHBOARD] ?: false
        val monthlyDailyBudget = prefs[Keys.MONTHLY_DAILY_BUDGET]?.takeIf { it > 0L }
        val customExpenseCategories = decodeExpenseCategories(prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON])
        val customIncomeCategories = decodeIncomeCategories(prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON])
        val includeBonusInBurdenRatio = prefs[Keys.INCLUDE_BONUS_IN_BURDEN_RATIO] ?: false
        val spriteEnabled = prefs[Keys.DREAM_SPRITE_ENABLED] ?: true
        val voiceStyle = SpriteVoiceStyle.entries.firstOrNull { it.name == prefs[Keys.SPRITE_VOICE_STYLE] }
            ?: SpriteVoiceStyle.WARM_HUMOR
        val customStyleNote = when (val res = SpriteStyleGuard.validateCustomStyle(prefs[Keys.CUSTOM_SPRITE_STYLE_NOTE].orEmpty())) {
            is StyleValidationResult.Valid -> res.sanitizedText
            is StyleValidationResult.Rejected -> ""
        }
        val lastDailyAccountId = prefs[Keys.LAST_DAILY_ACCOUNT_ID].orEmpty()
        val lastDailyPaymentMethod = io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod.entries
            .firstOrNull { it.name == prefs[Keys.LAST_DAILY_PAYMENT_METHOD] }
            ?: io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod.CASH
        val lastDailyPaymentBankName = prefs[Keys.LAST_DAILY_PAYMENT_BANK_NAME].orEmpty()
        val categoryBudgets = decodeCategoryBudgets(prefs[Keys.CATEGORY_BUDGETS_JSON])
        val customSubcategories = decodeCustomSubcategories(prefs[Keys.CUSTOM_SUBCATEGORIES_JSON])
        val cloudSyncEnabled = prefs[Keys.CLOUD_SYNC_ENABLED] ?: false
        val statementRulesCloudSyncEnabled = prefs[Keys.STATEMENT_RULES_CLOUD_SYNC_ENABLED] ?: false
        val dismissedUnconfiguredBankKeys = decodeDismissedBankKeys(prefs[Keys.DISMISSED_UNCONFIGURED_BANK_KEYS_JSON])
        val fixedIncomeDateOverrides = decodeFixedIncomeDateOverrides(prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON])
        val scheduledBillOverrides = decodeScheduledBillOverrides(prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON])
        val autoBillDeductionBaselineMonth = prefs[Keys.AUTO_BILL_DEDUCTION_BASELINE_MONTH]
            ?.trim()
            ?.takeIf { it.matches(FIXED_INCOME_CYCLE_REGEX) }
            .orEmpty()
        AppPreferences(
            themeMode = theme,
            dynamicColorEnabled = dynamicColor,
            latinFont = latinFont,
            cjkFont = cjkFont,
            language = language,
            globalReminderEnabled = reminder,
            reminderLeadDays = reminderLeadDays,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            customCategories = customCategories,
            autoCheckUpdates = autoCheck,
            includeMortgagesInDashboard = includeMortgages,
            includeDonationsInDashboard = includeDonations,
            includeDailyExpensesInDashboard = includeDailyExpenses,
            monthlyDailyBudget = monthlyDailyBudget,
            customExpenseCategories = customExpenseCategories,
            customIncomeCategories = customIncomeCategories,
            includeBonusInBurdenRatio = includeBonusInBurdenRatio,
            dreamSpriteEnabled = spriteEnabled,
            spriteVoiceStyle = voiceStyle,
            customSpriteStyleNote = customStyleNote,
            lastDailyAccountId = lastDailyAccountId,
            lastDailyPaymentMethod = lastDailyPaymentMethod,
            lastDailyPaymentBankName = lastDailyPaymentBankName,
            categoryBudgets = categoryBudgets,
            customSubcategories = customSubcategories,
            cloudSyncEnabled = cloudSyncEnabled,
            statementRulesCloudSyncEnabled = statementRulesCloudSyncEnabled,
            dismissedUnconfiguredBankKeys = dismissedUnconfiguredBankKeys,
            fixedIncomeDateOverrides = fixedIncomeDateOverrides,
            scheduledBillOverrides = scheduledBillOverrides,
            autoBillDeductionBaselineMonth = autoBillDeductionBaselineMonth
        )
    }

    /** 切換主要帳本雲端同步開關（預設關閉，登入後由使用者自主啟用或暫停）。 */
    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { it[Keys.CLOUD_SYNC_ENABLED] = enabled }
    }

    /** 切換 AI 帳單記憶規則雲端同步開關（獨立於主帳本，預設關閉）。 */
    suspend fun setStatementRulesCloudSyncEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { it[Keys.STATEMENT_RULES_CLOUD_SYNC_ENABLED] = enabled }
    }

    /** 記錄使用者主動刪除的銀行標準化鍵值，避免後續反覆出現在「尚待設定結帳日」提示區。 */
    suspend fun addDismissedUnconfiguredBankKey(bankKey: String) {
        val clean = bankKey.trim().lowercase().take(60)
        if (clean.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val next = decodeDismissedBankKeys(prefs[Keys.DISMISSED_UNCONFIGURED_BANK_KEYS_JSON])
                .toMutableSet()
            next.add(clean)
            prefs[Keys.DISMISSED_UNCONFIGURED_BANK_KEYS_JSON] = encodeCategories(next.sorted())
        }
    }

    /** 當使用者主動重新新增該銀行設定時，自動解除原本的忽略狀態（含同銀行別名鍵值）。 */
    suspend fun removeDismissedUnconfiguredBankKey(bankKey: String) {
        val clean = bankKey.trim().lowercase().take(60)
        if (clean.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val next = decodeDismissedBankKeys(prefs[Keys.DISMISSED_UNCONFIGURED_BANK_KEYS_JSON])
                .toMutableSet()
            val removed = next.removeAll { existingKey ->
                existingKey.equals(clean, ignoreCase = true) ||
                    io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine.isSameBank(existingKey, clean)
            }
            if (removed) {
                prefs[Keys.DISMISSED_UNCONFIGURED_BANK_KEYS_JSON] = encodeCategories(next.sorted())
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.appPreferencesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLatinFont(font: LatinFontOption) {
        context.appPreferencesDataStore.edit { it[Keys.LATIN_FONT] = font.name }
    }

    suspend fun setCjkFont(font: CjkFontOption) {
        context.appPreferencesDataStore.edit { it[Keys.CJK_FONT] = font.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.appPreferencesDataStore.edit { it[Keys.LANGUAGE_TAG] = language.tag }
    }

    suspend fun setGlobalReminderEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { it[Keys.GLOBAL_REMINDER] = enabled }
    }

    /**
     * 儲存使用者在工具箱多選的提醒時機集合。
     * 保護不變量：至少須保留 1 項時機，避免總開關開啟卻永遠不觸發通知的假性啟用狀態。
     */
    suspend fun setReminderLeadDays(days: Set<ReminderLeadDay>) {
        if (days.isEmpty()) return
        val encoded = ReminderLeadDay.ordered(days).joinToString(",") { it.name }
        context.appPreferencesDataStore.edit { it[Keys.REMINDER_LEAD_DAYS] = encoded }
    }

    /** 儲存使用者透過 M3 Expressive ScrollField 滾輪設定的每日提醒時間（24 小時制）。 */
    suspend fun setReminderTime(hour: Int, minute: Int) {
        context.appPreferencesDataStore.edit {
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun addCustomCategory(rawName: String) {
        val cleaned = rawName.trim().take(40)
        if (cleaned.isEmpty() || !InstallmentCategory.isCustom(cleaned)) return
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeCategories(prefs[Keys.CUSTOM_CATEGORIES_JSON]).toMutableList()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(cleaned)
                prefs[Keys.CUSTOM_CATEGORIES_JSON] = encodeCategories(current)
            }
        }
    }

    suspend fun removeCustomCategory(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val updated = decodeCategories(prefs[Keys.CUSTOM_CATEGORIES_JSON])
                .filterNot { it.equals(cleaned, ignoreCase = true) }
            prefs[Keys.CUSTOM_CATEGORIES_JSON] = encodeCategories(updated)
        }
    }

    /**
     * 僅在使用者尚未初始化自訂分類清單（首次升級或新裝置登入雲端同步）時，
     * 將既有帳本中的自訂分類一次性回填至 DataStore；若使用者後續於設定頁刪除分類，絕不會被舊帳本覆寫回來。
     */
    suspend fun seedCustomCategoriesIfUnset(rawCategories: List<String>) {
        val valid = rawCategories
            .map { it.trim().take(40) }
            .filter { it.isNotEmpty() && InstallmentCategory.isCustom(it) }
            .distinctBy { it.lowercase() }
        if (valid.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            if (prefs[Keys.CUSTOM_CATEGORIES_JSON] == null) {
                prefs[Keys.CUSTOM_CATEGORIES_JSON] = encodeCategories(valid)
            }
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    suspend fun setIncludeMortgagesInDashboard(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_MORTGAGES_IN_DASHBOARD] = enabled
        }
    }

    suspend fun setIncludeDonationsInDashboard(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_DONATIONS_IN_DASHBOARD] = enabled
        }
    }

    suspend fun setIncludeDailyExpensesInDashboard(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_DAILY_EXPENSES_IN_DASHBOARD] = enabled
        }
    }

    suspend fun setMonthlyDailyBudget(amount: Long?) {
        context.appPreferencesDataStore.edit { prefs ->
            val sanitized = amount?.takeIf { it > 0L }
            if (sanitized == null) {
                prefs.remove(Keys.MONTHLY_DAILY_BUDGET)
            } else {
                prefs[Keys.MONTHLY_DAILY_BUDGET] = sanitized
            }
        }
    }

    /** 記住使用者上次日常記帳選用的帳戶與付款方式，讓下次開啟記帳面板時自動帶入。 */
    suspend fun setLastDailyAccountSelection(
        accountId: String,
        paymentMethod: io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod,
        bankName: String
    ) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.LAST_DAILY_ACCOUNT_ID] = accountId.trim().take(128)
            prefs[Keys.LAST_DAILY_PAYMENT_METHOD] = paymentMethod.name
            prefs[Keys.LAST_DAILY_PAYMENT_BANK_NAME] = bankName.trim().take(60)
        }
    }

    /** 設定或清除單一主分類的獨立月預算（amount <= 0 或 null 表示清除）。 */
    suspend fun setCategoryBudget(rawCategory: String, amount: Long?) {
        val catKey = DailyExpenseCategory.normalizeForStorage(rawCategory)
        context.appPreferencesDataStore.edit { prefs ->
            val map = decodeCategoryBudgets(prefs[Keys.CATEGORY_BUDGETS_JSON]).toMutableMap()
            val clean = amount?.takeIf { it > 0L }
            if (clean == null) {
                map.remove(catKey)
            } else {
                map[catKey] = clean.coerceAtMost(io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine.MAX_AMOUNT)
            }
            prefs[Keys.CATEGORY_BUDGETS_JSON] = encodeCategoryBudgets(map)
        }
    }

    /** 合併匯入多組分類月預算。 */
    suspend fun mergeCategoryBudgets(incoming: Map<String, Long>) {
        if (incoming.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val map = decodeCategoryBudgets(prefs[Keys.CATEGORY_BUDGETS_JSON]).toMutableMap()
            incoming.forEach { (rawCat, limit) ->
                if (limit > 0L) {
                    val key = DailyExpenseCategory.normalizeForStorage(rawCat)
                    map[key] = limit.coerceAtMost(io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine.MAX_AMOUNT)
                }
            }
            prefs[Keys.CATEGORY_BUDGETS_JSON] = encodeCategoryBudgets(map)
        }
    }

    /** 在指定主分類下新增自訂子分類（自動正規化去重與上限控管）。 */
    suspend fun addCustomSubcategory(rawCategory: String, rawSubcategory: String) {
        val catKey = DailyExpenseCategory.normalizeForStorage(rawCategory)
        val cleaned = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(rawSubcategory)
        if (cleaned.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val map = decodeCustomSubcategories(prefs[Keys.CUSTOM_SUBCATEGORIES_JSON]).toMutableMap()
            val list = map[catKey].orEmpty().toMutableList()
            if (list.none { it.equals(cleaned, ignoreCase = true) } &&
                list.size < io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.MAX_CUSTOM_SUBCATEGORIES_PER_CATEGORY
            ) {
                list.add(cleaned)
                map[catKey] = list
                prefs[Keys.CUSTOM_SUBCATEGORIES_JSON] = encodeCustomSubcategories(map)
            }
        }
    }

    /** 移除指定主分類下的單一自訂子分類。 */
    suspend fun removeCustomSubcategory(rawCategory: String, rawSubcategory: String) {
        val catKey = DailyExpenseCategory.normalizeForStorage(rawCategory)
        val cleaned = rawSubcategory.trim()
        if (cleaned.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val map = decodeCustomSubcategories(prefs[Keys.CUSTOM_SUBCATEGORIES_JSON]).toMutableMap()
            val updated = map[catKey].orEmpty().filterNot { it.equals(cleaned, ignoreCase = true) }
            if (updated.isEmpty()) {
                map.remove(catKey)
            } else {
                map[catKey] = updated
            }
            prefs[Keys.CUSTOM_SUBCATEGORIES_JSON] = encodeCustomSubcategories(map)
        }
    }

    /** 合併匯入多組自訂子分類。 */
    suspend fun mergeCustomSubcategories(incoming: Map<String, List<String>>) {
        if (incoming.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val map = decodeCustomSubcategories(prefs[Keys.CUSTOM_SUBCATEGORIES_JSON]).toMutableMap()
            incoming.forEach { (rawCat, subs) ->
                val catKey = DailyExpenseCategory.normalizeForStorage(rawCat)
                val merged = (map[catKey].orEmpty() + subs.map {
                    io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(it)
                })
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                    .take(io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.MAX_CUSTOM_SUBCATEGORIES_PER_CATEGORY)
                if (merged.isNotEmpty()) {
                    map[catKey] = merged
                }
            }
            prefs[Keys.CUSTOM_SUBCATEGORIES_JSON] = encodeCustomSubcategories(map)
        }
    }

    private fun decodeCategoryBudgets(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val amount = obj.optLong(key, 0L)
                if (amount > 0L) {
                    result[DailyExpenseCategory.normalizeForStorage(key)] = amount
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeCategoryBudgets(budgets: Map<String, Long>): String =
        JSONObject().apply {
            budgets.forEach { (k, v) -> if (v > 0L) put(k, v) }
        }.toString()

    private fun decodeCustomSubcategories(raw: String?): Map<String, List<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, List<String>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val arr = obj.optJSONArray(key) ?: continue
                val subs = buildList {
                    for (i in 0 until arr.length()) {
                        val sub = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
                            .normalizeSubcategory(arr.optString(i, ""))
                        if (sub.isNotEmpty()) add(sub)
                    }
                }.distinctBy { it.lowercase() }
                if (subs.isNotEmpty()) {
                    result[DailyExpenseCategory.normalizeForStorage(key)] = subs
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeCustomSubcategories(map: Map<String, List<String>>): String =
        JSONObject().apply {
            map.forEach { (k, list) ->
                if (list.isNotEmpty()) {
                    put(k, JSONArray().apply { list.forEach { put(it) } })
                }
            }
        }.toString()

    suspend fun addCustomExpenseCategory(rawName: String) {
        val cleaned = rawName.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
        if (cleaned.isEmpty() || !DailyExpenseCategory.isCustom(cleaned)) return
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeExpenseCategories(prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON]).toMutableList()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(cleaned)
                prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON] = encodeCategories(current)
            }
        }
    }

    suspend fun renameCustomExpenseCategory(oldName: String, newRawName: String) {
        val cleanedOld = oldName.trim()
        val cleanedNew = newRawName.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
        if (cleanedOld.isEmpty() || cleanedNew.isEmpty() || !DailyExpenseCategory.isCustom(cleanedNew)) return
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeExpenseCategories(prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.equals(cleanedOld, ignoreCase = true) }
            if (idx >= 0) {
                current[idx] = cleanedNew
            } else if (current.none { it.equals(cleanedNew, ignoreCase = true) }) {
                current.add(cleanedNew)
            }
            val deduplicated = current.distinctBy { it.lowercase() }
            prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON] = encodeCategories(deduplicated)
        }
    }

    suspend fun removeCustomExpenseCategory(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val updated = decodeExpenseCategories(prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON])
                .filterNot { it.equals(cleaned, ignoreCase = true) }
            prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON] = encodeCategories(updated)
        }
    }

    suspend fun seedCustomExpenseCategoriesIfUnset(rawCategories: List<String>) {
        val valid = rawCategories
            .map { it.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && DailyExpenseCategory.isCustom(it) }
            .distinctBy { it.lowercase() }
        if (valid.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            if (prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON] == null) {
                prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON] = encodeCategories(valid)
            }
        }
    }

    suspend fun mergeCustomExpenseCategories(rawCategories: List<String>) {
        val incoming = rawCategories
            .map { it.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && DailyExpenseCategory.isCustom(it) }
        if (incoming.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val merged = (decodeExpenseCategories(prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON]) + incoming)
                .distinctBy { it.lowercase() }
            prefs[Keys.CUSTOM_EXPENSE_CATEGORIES_JSON] = encodeCategories(merged)
        }
    }

    suspend fun setIncludeBonusInBurdenRatio(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_BONUS_IN_BURDEN_RATIO] = enabled
        }
    }

    suspend fun addCustomIncomeCategory(rawName: String) {
        val cleaned = rawName.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
        if (cleaned.isEmpty() || !IncomeCategory.isCustom(cleaned)) return
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeIncomeCategories(prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON]).toMutableList()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(cleaned)
                prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON] = encodeCategories(current)
            }
        }
    }

    suspend fun renameCustomIncomeCategory(oldName: String, newRawName: String) {
        val cleanedOld = oldName.trim()
        val cleanedNew = newRawName.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
        if (cleanedOld.isEmpty() || cleanedNew.isEmpty() || !IncomeCategory.isCustom(cleanedNew)) return
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeIncomeCategories(prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.equals(cleanedOld, ignoreCase = true) }
            if (idx >= 0) {
                current[idx] = cleanedNew
            } else if (current.none { it.equals(cleanedNew, ignoreCase = true) }) {
                current.add(cleanedNew)
            }
            val deduplicated = current.distinctBy { it.lowercase() }
            prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON] = encodeCategories(deduplicated)
        }
    }

    suspend fun removeCustomIncomeCategory(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val updated = decodeIncomeCategories(prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON])
                .filterNot { it.equals(cleaned, ignoreCase = true) }
            prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON] = encodeCategories(updated)
        }
    }

    /**
     * 僅在使用者尚未初始化自訂收入類別清單（例如新裝置登入雲端同步或匯入 JSON 備份）時回填，
     * 避免後續使用者主動刪除的分類被自動覆寫回來。
     */
    suspend fun seedCustomIncomeCategoriesIfUnset(rawCategories: List<String>) {
        val valid = rawCategories
            .map { it.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && IncomeCategory.isCustom(it) }
            .distinctBy { it.lowercase() }
        if (valid.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            if (prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON] == null) {
                prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON] = encodeCategories(valid)
            }
        }
    }

    /**
     * 匯入 JSON 備份時將備份檔內的自訂收入類別合併至本機清單（保留既有類別並去重）。
     */
    suspend fun mergeCustomIncomeCategories(rawCategories: List<String>) {
        val incoming = rawCategories
            .map { it.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && IncomeCategory.isCustom(it) }
        if (incoming.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val merged = (decodeIncomeCategories(prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON]) + incoming)
                .distinctBy { it.lowercase() }
            prefs[Keys.CUSTOM_INCOME_CATEGORIES_JSON] = encodeCategories(merged)
        }
    }

    suspend fun setDreamSpriteEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.DREAM_SPRITE_ENABLED] = enabled
        }
    }

    suspend fun setSpriteVoiceStyle(style: SpriteVoiceStyle) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.SPRITE_VOICE_STYLE] = style.name
        }
    }

    suspend fun setCustomSpriteStyleNote(rawNote: String): StyleValidationResult {
        val checked = SpriteStyleGuard.validateCustomStyle(rawNote)
        if (checked is StyleValidationResult.Valid) {
            context.appPreferencesDataStore.edit { prefs ->
                if (checked.sanitizedText.isEmpty()) {
                    prefs.remove(Keys.CUSTOM_SPRITE_STYLE_NOTE)
                } else {
                    prefs[Keys.CUSTOM_SPRITE_STYLE_NOTE] = checked.sanitizedText
                }
            }
        }
        return checked
    }

    override suspend fun loadPool(dateKey: String, languageTag: String): DailySpritePool {
        val raw = runCatching {
            context.appPreferencesDataStore.data.first()[Keys.SPRITE_DAILY_POOL_JSON]
        }.getOrNull()
        if (raw.isNullOrBlank()) {
            return DailySpritePool(dateKey = dateKey, languageTag = languageTag)
        }
        return runCatching {
            val root = JSONObject(raw)
            val savedDate = root.optString("dateKey", "")
            val savedLang = root.optString("languageTag", "")
            if (savedDate != dateKey || !savedLang.equals(languageTag, ignoreCase = true)) {
                DailySpritePool(dateKey = dateKey, languageTag = languageTag)
            } else {
                val arr = root.optJSONArray("whispers") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        // 單筆隔離解析，避免單一異常項目讓整天已累積的分析與配額全部遺失
                        try {
                            val obj = arr.optJSONObject(i) ?: continue
                            val text = obj.optString("text", "").trim()
                            if (text.isEmpty()) continue
                            val lensName = obj.optString("lens", SpriteInsightLens.HOLISTIC_DEEP.name)
                            val lens = SpriteInsightLens.entries.firstOrNull { it.name == lensName }
                                ?: SpriteInsightLens.HOLISTIC_DEEP
                            val voiceStyleName = obj.optString("voiceStyle", SpriteVoiceStyle.WARM_HUMOR.name)
                            val voiceStyle = SpriteVoiceStyle.entries.firstOrNull { it.name == voiceStyleName }
                                ?: SpriteVoiceStyle.WARM_HUMOR
                            val structuredObj = obj.optJSONObject("structuredInsight")
                            val structured = if (structuredObj != null) {
                                io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
                                    .fromJsonObject(structuredObj)
                            } else {
                                null
                            }
                            val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                            val ledgerFingerprint = obj.optString("ledgerFingerprint", "")
                            val learningVersion = obj.optInt("learningVersion", 0)
                            add(
                                DailySpriteWhisper(
                                    lens = lens,
                                    text = text,
                                    createdAt = createdAt,
                                    voiceStyle = voiceStyle,
                                    structuredInsight = structured,
                                    ledgerFingerprint = ledgerFingerprint,
                                    learningVersion = learningVersion
                                )
                            )
                        } catch (_: Throwable) {
                            // 單筆損毀略過，保留其餘有效分析
                        }
                    }
                }.take(MAX_PERSISTED_DAILY_WHISPERS)
                DailySpritePool(dateKey = dateKey, languageTag = languageTag, whispers = items)
            }
        }.onFailure { err ->
            try {
                Log.w("PreferencesRepository", "Failed to parse SPRITE_DAILY_POOL_JSON", err)
            } catch (_: Throwable) {
            }
        }.getOrDefault(DailySpritePool(dateKey = dateKey, languageTag = languageTag))
    }

    override suspend fun savePool(pool: DailySpritePool) {
        val capped = pool.whispers.take(MAX_PERSISTED_DAILY_WHISPERS)
        val arr = JSONArray().apply {
            capped.forEach { w ->
                put(
                    JSONObject().apply {
                        put("lens", w.lens.name)
                        put("text", w.text)
                        put("createdAt", w.createdAt)
                        put("voiceStyle", w.voiceStyle.name)
                        if (w.structuredInsight != null) {
                            put("structuredInsight", w.structuredInsight.toJsonObject())
                        }
                        if (w.ledgerFingerprint.isNotEmpty()) {
                            put("ledgerFingerprint", w.ledgerFingerprint)
                        }
                        put("learningVersion", w.learningVersion)
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("dateKey", pool.dateKey)
            put("languageTag", pool.languageTag)
            put("whispers", arr)
        }.toString()
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.SPRITE_DAILY_POOL_JSON] = payload
        }
    }

    override suspend fun clearPool() {
        context.appPreferencesDataStore.edit { prefs ->
            prefs.remove(Keys.SPRITE_DAILY_POOL_JSON)
        }
    }

    /**
     * 讀取「聖經智慧」跨日已引用過的經文章節黑名單，避免隔天重置語錄池後 AI 重複引用近期經文。
     */
    override suspend fun loadRecentBibleRefs(): List<String> {
        val raw = runCatching {
            context.appPreferencesDataStore.data.first()[Keys.SPRITE_USED_BIBLE_VERSES_JSON]
        }.getOrNull()
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val ref = arr.optString(i, "").trim()
                    if (ref.isNotEmpty()) add(ref)
                }
            }.distinct()
        }.getOrDefault(emptyList())
    }

    /**
     * 儲存「聖經智慧」最新的跨日已引用經文章節黑名單（由引擎維護近期上限）。
     */
    override suspend fun saveRecentBibleRefs(refs: List<String>) {
        val encoded = JSONArray().apply {
            refs.distinct().forEach { put(it) }
        }.toString()
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.SPRITE_USED_BIBLE_VERSES_JSON] = encoded
        }
    }

    /**
     * 持續觀察桌面小工具的預設顯示設定模板。
     * 為什麼需要 Flow：Jetpack Glance 在 Active `AppWidgetSession` 期間呼叫 `update()` 只會重組 `provideContent`，
     * 不會重跑 `provideGlance()`；提供 Flow 讓小工具可在組合階段即時反應預設模板變動。
     */
    val defaultWidgetConfigFlow: Flow<DreamWidgetDisplayConfig> =
        context.appPreferencesDataStore.data.map { prefs ->
            DreamWidgetDisplayConfig.fromJsonString(prefs[Keys.WIDGET_DEFAULT_CONFIG_JSON])
        }

    /**
     * 讀取桌面小工具的預設顯示設定模板（供新增小工具繼承與工具箱設定頁使用）。
     */
    suspend fun loadDefaultWidgetConfig(): DreamWidgetDisplayConfig {
        val raw = try {
            context.appPreferencesDataStore.data.first()[Keys.WIDGET_DEFAULT_CONFIG_JSON]
        } catch (_: Throwable) {
            null
        }
        return DreamWidgetDisplayConfig.fromJsonString(raw)
    }

    /**
     * 儲存桌面小工具的預設顯示設定模板。
     */
    suspend fun saveDefaultWidgetConfig(config: DreamWidgetDisplayConfig) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.WIDGET_DEFAULT_CONFIG_JSON] = config.ensureAtLeastOneSectionEnabled().toJsonString()
        }
    }

    /**
     * 持續觀察「日常記帳快手」桌面小工具的預設顯示設定模板。
     */
    val defaultBookkeepingWidgetConfigFlow: Flow<BookkeepingWidgetDisplayConfig> =
        context.appPreferencesDataStore.data.map { prefs ->
            BookkeepingWidgetDisplayConfig.fromJsonString(prefs[Keys.BOOKKEEPING_WIDGET_DEFAULT_CONFIG_JSON])
        }

    /**
     * 讀取「日常記帳快手」桌面小工具的預設顯示設定模板。
     */
    suspend fun loadDefaultBookkeepingWidgetConfig(): BookkeepingWidgetDisplayConfig {
        val raw = try {
            context.appPreferencesDataStore.data.first()[Keys.BOOKKEEPING_WIDGET_DEFAULT_CONFIG_JSON]
        } catch (_: Throwable) {
            null
        }
        return BookkeepingWidgetDisplayConfig.fromJsonString(raw)
    }

    /**
     * 儲存「日常記帳快手」桌面小工具的預設顯示設定模板。
     */
    suspend fun saveDefaultBookkeepingWidgetConfig(config: BookkeepingWidgetDisplayConfig) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[Keys.BOOKKEEPING_WIDGET_DEFAULT_CONFIG_JSON] =
                config.ensureAtLeastOneSectionEnabled().toJsonString()
        }
    }

    /**
     * 讀取目前是否開啟「圓夢小精靈」，供桌面小工具決定剩餘空間要顯示小精靈互動舞台或由卡片撐滿。
     */
    suspend fun isDreamSpriteEnabled(): Boolean {
        val prefs = context.appPreferencesDataStore.data.first()
        return prefs[Keys.DREAM_SPRITE_ENABLED] ?: true
    }

    private fun decodeCategories(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim().take(40)
                    if (value.isNotEmpty() && InstallmentCategory.isCustom(value)) {
                        add(value)
                    }
                }
            }.distinctBy { it.lowercase() }
        }.getOrDefault(emptyList())
    }

    private fun decodeIncomeCategories(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
                    if (value.isNotEmpty() && IncomeCategory.isCustom(value)) {
                        add(value)
                    }
                }
            }.distinctBy { it.lowercase() }
        }.getOrDefault(emptyList())
    }

    private fun decodeExpenseCategories(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
                    if (value.isNotEmpty() && DailyExpenseCategory.isCustom(value)) {
                        add(value)
                    }
                }
            }.distinctBy { it.lowercase() }
        }.getOrDefault(emptyList())
    }

    private fun encodeCategories(categories: List<String>): String =
        JSONArray().apply {
            categories.forEach { put(it) }
        }.toString()

    /**
     * 解析儲存在 DataStore 的提醒時機字串；若為首次使用或資料損毀則回落至預設「前 1 天 + 當天」。
     */
    private fun decodeReminderLeadDays(raw: String?): Set<ReminderLeadDay> {
        if (raw.isNullOrBlank()) return ReminderLeadDay.DEFAULT_SET
        val parsed = raw.split(",")
            .mapNotNull { token -> ReminderLeadDay.entries.firstOrNull { it.name == token.trim() } }
            .toSet()
        return parsed.ifEmpty { ReminderLeadDay.DEFAULT_SET }
    }

    /** 設定或清除單筆固定收入於指定月份（yyyy-MM）的實際入帳日覆寫。 */
    suspend fun setFixedIncomeDateOverride(
        incomeId: String,
        cycleYearMonth: String,
        overrideDateIso: String?
    ) {
        val cleanId = incomeId.trim()
        val cleanCycle = cycleYearMonth.trim().take(7)
        if (cleanId.isEmpty() || !cleanCycle.matches(FIXED_INCOME_CYCLE_REGEX)) return
        val key = "$cleanId|$cleanCycle"
        val validDate = overrideDateIso?.trim()?.take(10)?.takeIf {
            io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine.parseLocalDate(it) != null
        }
        context.appPreferencesDataStore.edit { prefs ->
            val next = decodeFixedIncomeDateOverrides(prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON])
                .toMutableMap()
            if (validDate == null) {
                next.remove(key)
            } else {
                next[key] = validDate
            }
            prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON] = encodeFixedIncomeDateOverrides(next)
        }
    }

    /** 刪除固定收入紀錄時一併清除該項目的各月份入帳日覆寫。 */
    suspend fun removeFixedIncomeDateOverridesForIncome(incomeId: String) {
        val cleanId = incomeId.trim()
        if (cleanId.isEmpty()) return
        val prefix = "$cleanId|"
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeFixedIncomeDateOverrides(prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON])
            val filtered = current.filterKeys { !it.startsWith(prefix) }
            if (filtered.size != current.size) {
                prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON] = encodeFixedIncomeDateOverrides(filtered)
            }
        }
    }

    /** 還原 JSON 備份時合併固定收入各月份入帳日覆寫。 */
    suspend fun mergeFixedIncomeDateOverrides(overrides: Map<String, String>) {
        if (overrides.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val next = decodeFixedIncomeDateOverrides(prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON])
                .toMutableMap()
            overrides.forEach { (rawKey, rawDate) ->
                if (isValidFixedIncomeOverrideEntry(rawKey, rawDate)) {
                    next[rawKey.trim()] = rawDate.trim().take(10)
                }
            }
            prefs[Keys.FIXED_INCOME_DATE_OVERRIDES_JSON] = encodeFixedIncomeDateOverrides(next)
        }
    }

    private fun decodeDismissedBankKeys(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val key = arr.optString(i, "").trim().lowercase().take(60)
                    if (key.isNotEmpty()) add(key)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun isValidFixedIncomeOverrideEntry(key: String, dateIso: String): Boolean {
        val parts = key.trim().split("|")
        if (parts.size != 2 || parts[0].isBlank() || !parts[1].matches(FIXED_INCOME_CYCLE_REGEX)) {
            return false
        }
        return io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine.parseLocalDate(dateIso.trim().take(10)) != null
    }

    private fun decodeFixedIncomeDateOverrides(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k, "").trim().take(10)
                    if (isValidFixedIncomeOverrideEntry(k, v)) {
                        put(k.trim(), v)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    /**
     * 確保自動帳單扣減活存的起始基準月份已鎖定（僅於首次尚未設定時寫入當月），
     * 防止既有使用者啟用此功能時，過去數年的舊房貸或分期一次性回溯扣爆現有活存餘額。
     */
    suspend fun ensureAutoBillDeductionBaselineMonth(currentMonthKey: String) {
        val cleanMonth = currentMonthKey.trim().take(7)
        if (!cleanMonth.matches(FIXED_INCOME_CYCLE_REGEX)) return
        context.appPreferencesDataStore.edit { prefs ->
            val existing = prefs[Keys.AUTO_BILL_DEDUCTION_BASELINE_MONTH]?.trim().orEmpty()
            if (!existing.matches(FIXED_INCOME_CYCLE_REGEX)) {
                prefs[Keys.AUTO_BILL_DEDUCTION_BASELINE_MONTH] = cleanMonth
            }
        }
    }

    /**
     * 設定或清除單筆自動帳單於指定月份（`KIND|sourceId|yyyy-MM`）的單月編輯覆寫。
     * 若傳入 null 或覆寫內容皆已回復預設，則自動刪除該鍵值以維持設定檔精簡。
     */
    suspend fun setScheduledBillOverride(
        overrideKey: String,
        override: ScheduledBillMonthlyOverride?
    ) {
        val cleanKey = overrideKey.trim()
        if (!isValidScheduledBillOverrideKey(cleanKey)) return
        val sanitized = override?.let(::sanitizeScheduledBillOverride)
        context.appPreferencesDataStore.edit { prefs ->
            val next = decodeScheduledBillOverrides(prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON])
                .toMutableMap()
            if (sanitized == null || sanitized.isEmpty) {
                next.remove(cleanKey)
            } else {
                next[cleanKey] = sanitized
            }
            prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON] = encodeScheduledBillOverrides(next)
        }
    }

    /** 刪除房貸／分期／愛心捐款主資料時，一併清除對應來源的各月份覆寫紀錄，避免殘留孤兒鍵。 */
    suspend fun removeScheduledBillOverridesForSource(
        kind: ScheduledBillKind,
        sourceId: String
    ) {
        val cleanId = sourceId.trim()
        if (cleanId.isEmpty()) return
        val prefix = "${kind.name}|$cleanId|"
        context.appPreferencesDataStore.edit { prefs ->
            val current = decodeScheduledBillOverrides(prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON])
            val filtered = current.filterKeys { !it.startsWith(prefix) }
            if (filtered.size != current.size) {
                prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON] = encodeScheduledBillOverrides(filtered)
            }
        }
    }

    /** 還原 JSON 備份時合併各月份自動帳單編輯覆寫。 */
    suspend fun mergeScheduledBillOverrides(overrides: Map<String, ScheduledBillMonthlyOverride>) {
        if (overrides.isEmpty()) return
        context.appPreferencesDataStore.edit { prefs ->
            val next = decodeScheduledBillOverrides(prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON])
                .toMutableMap()
            overrides.forEach { (rawKey, rawOverride) ->
                val cleanKey = rawKey.trim()
                val sanitized = sanitizeScheduledBillOverride(rawOverride)
                if (isValidScheduledBillOverrideKey(cleanKey) && !sanitized.isEmpty) {
                    next[cleanKey] = sanitized
                }
            }
            prefs[Keys.SCHEDULED_BILL_OVERRIDES_JSON] = encodeScheduledBillOverrides(next)
        }
    }

    private fun isValidScheduledBillOverrideKey(key: String): Boolean {
        val parts = key.trim().split("|")
        if (parts.size != 3) return false
        val validKind = ScheduledBillKind.entries.any { it.name == parts[0] }
        return validKind && parts[1].isNotBlank() && parts[2].matches(FIXED_INCOME_CYCLE_REGEX)
    }

    private fun sanitizeScheduledBillOverride(
        raw: ScheduledBillMonthlyOverride
    ): ScheduledBillMonthlyOverride {
        val validDate = raw.overrideDateIso?.trim()?.take(10)?.takeIf {
            DailyExpenseEngine.parseLocalDate(it) != null
        }
        val validAmount = raw.overrideAmount?.takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT }
        val validAccountId = raw.overrideAccountId?.trim()?.take(64)?.ifEmpty { null }
        val validNote = raw.overrideNote?.trim()?.take(200)?.ifEmpty { null }
        return ScheduledBillMonthlyOverride(
            overrideDateIso = validDate,
            overrideAmount = validAmount,
            overrideAccountId = validAccountId,
            overrideNote = validNote,
            skipped = raw.skipped
        )
    }

    private fun decodeScheduledBillOverrides(raw: String?): Map<String, ScheduledBillMonthlyOverride> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    if (!isValidScheduledBillOverrideKey(k)) continue
                    val itemObj = obj.optJSONObject(k) ?: continue
                    val parsed = sanitizeScheduledBillOverride(
                        ScheduledBillMonthlyOverride(
                            overrideDateIso = itemObj.optString("overrideDateIso", "").ifBlank { null },
                            overrideAmount = if (itemObj.has("overrideAmount") && !itemObj.isNull("overrideAmount")) {
                                itemObj.optLong("overrideAmount", -1L).takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT }
                            } else {
                                null
                            },
                            overrideAccountId = itemObj.optString("overrideAccountId", "").ifBlank { null },
                            overrideNote = itemObj.optString("overrideNote", "").ifBlank { null },
                            skipped = itemObj.optBoolean("skipped", false)
                        )
                    )
                    if (!parsed.isEmpty) {
                        put(k, parsed)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeScheduledBillOverrides(overrides: Map<String, ScheduledBillMonthlyOverride>): String =
        JSONObject().apply {
            overrides.forEach { (k, v) ->
                val sanitized = sanitizeScheduledBillOverride(v)
                if (isValidScheduledBillOverrideKey(k) && !sanitized.isEmpty) {
                    put(
                        k,
                        JSONObject().apply {
                            sanitized.overrideDateIso?.let { put("overrideDateIso", it) }
                            sanitized.overrideAmount?.let { put("overrideAmount", it) }
                            sanitized.overrideAccountId?.let { put("overrideAccountId", it) }
                            sanitized.overrideNote?.let { put("overrideNote", it) }
                            if (sanitized.skipped) put("skipped", true)
                        }
                    )
                }
            }
        }.toString()

    private fun encodeFixedIncomeDateOverrides(overrides: Map<String, String>): String =
        JSONObject().apply {
            overrides.forEach { (k, v) -> put(k, v) }
        }.toString()

    private companion object {
        val FIXED_INCOME_CYCLE_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")
    }
}
