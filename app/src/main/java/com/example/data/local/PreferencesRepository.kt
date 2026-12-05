package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppPreferences
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 檔案層級：Data / Jetpack DataStore 偏好設定儲存層
 * 套用模式：Repository Pattern
 * 原生 API：Jetpack DataStore Preferences
 *
 * 為什麼這樣設計（Why）：
 * 以非同步型別安全的 DataStore 取代傳統 SharedPreferences，
 * 儲存主題模式（淺色／深色／跟隨系統）、介面語言（繁中／英文）與全域提醒開關。
 */
private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "installment_ledger_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val GLOBAL_REMINDER = booleanPreferencesKey("global_reminder_enabled")
    }

    val preferencesFlow: Flow<AppPreferences> = context.appPreferencesDataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
            ?: ThemeMode.SYSTEM
        val language = prefs[Keys.LANGUAGE_TAG]?.let { AppLanguage.fromTag(it) }
            ?: com.example.core.LocaleHelper.getSavedLanguage(context)
        val reminder = prefs[Keys.GLOBAL_REMINDER] ?: true
        AppPreferences(
            themeMode = theme,
            language = language,
            globalReminderEnabled = reminder
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.appPreferencesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.appPreferencesDataStore.edit { it[Keys.LANGUAGE_TAG] = language.tag }
    }

    suspend fun setGlobalReminderEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { it[Keys.GLOBAL_REMINDER] = enabled }
    }
}
