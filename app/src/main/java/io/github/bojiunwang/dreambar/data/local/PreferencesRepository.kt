package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

/**
 * 檔案層級：Data / Jetpack DataStore 偏好設定儲存層
 * 套用模式：Repository Pattern
 * 原生 API：Jetpack DataStore Preferences
 *
 * 為什麼這樣設計（Why）：
 * 以非同步型別安全的 DataStore 取代傳統 SharedPreferences，
 * 儲存主題模式（淺色／深色／跟隨系統）、介面語言（繁中／英文）、全域提醒開關與使用者自訂消費分類清單。
 */
private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "installment_ledger_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val LATIN_FONT = stringPreferencesKey("latin_font_option")
        val CJK_FONT = stringPreferencesKey("cjk_font_option")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val GLOBAL_REMINDER = booleanPreferencesKey("global_reminder_enabled")
        val CUSTOM_CATEGORIES_JSON = stringPreferencesKey("custom_categories_json")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val INCLUDE_MORTGAGES_IN_DASHBOARD = booleanPreferencesKey("include_mortgages_in_dashboard")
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
        val customCategories = decodeCategories(prefs[Keys.CUSTOM_CATEGORIES_JSON])
        val autoCheck = prefs[Keys.AUTO_CHECK_UPDATES] ?: true
        val includeMortgages = prefs[Keys.INCLUDE_MORTGAGES_IN_DASHBOARD] ?: false
        AppPreferences(
            themeMode = theme,
            dynamicColorEnabled = dynamicColor,
            latinFont = latinFont,
            cjkFont = cjkFont,
            language = language,
            globalReminderEnabled = reminder,
            customCategories = customCategories,
            autoCheckUpdates = autoCheck,
            includeMortgagesInDashboard = includeMortgages
        )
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

    private fun encodeCategories(categories: List<String>): String =
        JSONArray().apply {
            categories.forEach { put(it) }
        }.toString()
}
