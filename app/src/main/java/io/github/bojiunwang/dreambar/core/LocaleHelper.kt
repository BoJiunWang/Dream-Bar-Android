package io.github.bojiunwang.dreambar.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import java.util.Locale

/**
 * 檔案層級：Core / 雙語語系與 Context 包裝輔助層（minSdk 35 原生 LocaleManager）
 * 套用模式：Facade Pattern
 * 原生 API：android.app.LocaleManager、Context.createConfigurationContext、SharedPreferences
 *
 * 為什麼這樣設計（Why）：
 * minSdk 35 原生保證具備系統 Per-App LocaleManager（API 33+），免除舊版 SDK_INT 分支；
 * 同時於 MainActivity.attachBaseContext() 包裝基底 Context，確保所有 Dialog 與 DropdownMenu
 * 共享一致語系且不破壞 ComponentActivity 的 ActivityResultRegistryOwner。
 */
object LocaleHelper {
    private const val PREFS_NAME = "app_locale_prefs"
    private const val KEY_LANGUAGE_TAG = "selected_language_tag"

    fun toLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.ZH_TW -> Locale.TRADITIONAL_CHINESE
        AppLanguage.EN -> Locale.ENGLISH
    }

    fun getSavedLanguage(context: Context): AppLanguage {
        val saved = runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE_TAG, null)
        }.getOrNull()
        if (!saved.isNullOrBlank()) {
            return AppLanguage.fromTag(saved)
        }
        val sysAppTag = runCatching {
            context.getSystemService(LocaleManager::class.java)
                ?.applicationLocales
                ?.toLanguageTags()
        }.getOrNull()
        if (!sysAppTag.isNullOrBlank()) {
            return AppLanguage.fromTag(sysAppTag)
        }
        return AppLanguage.ZH_TW
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_TAG, language.tag)
            .commit()
    }

    fun wrapContext(base: Context, language: AppLanguage): Context {
        val locale = toLocale(language)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    fun applyLanguageAndRecreate(activity: Activity, language: AppLanguage) {
        saveLanguage(activity, language)
        Locale.setDefault(toLocale(language))

        var systemWillRecreate = false
        try {
            val lm = activity.getSystemService(LocaleManager::class.java)
            if (lm != null) {
                val prevTags = lm.applicationLocales.toLanguageTags()
                if (!prevTags.equals(language.tag, ignoreCase = true)) {
                    lm.applicationLocales = LocaleList.forLanguageTags(language.tag)
                    systemWillRecreate = true
                }
            }
        } catch (_: Throwable) {
        }
        if (!systemWillRecreate) {
            activity.recreate()
        }
    }
}
