package io.github.bojiunwang.dreamprogress.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import io.github.bojiunwang.dreamprogress.domain.model.AppLanguage
import java.util.Locale

/**
 * 檔案層級：Core / 雙語語系與 Context 包裝輔助層
 * 套用模式：Facade Pattern（統一管理 SharedPreferences 同步語系持久化、attachBaseContext 與 LocaleManager）
 * 原生 API：Context.createConfigurationContext、LocaleManager (API 33+)、SharedPreferences
 *
 * 為什麼這樣設計（Why）：
 * 不可在 Jetpack Compose 中以 CompositionLocalProvider 覆蓋 LocalContext 為 createConfigurationContext()：
 * 1. createConfigurationContext() 回傳的 ContextImpl 不是 ActivityResultRegistryOwner，
 *    會導致 rememberLauncherForActivityResult（工具設定、AI 帳單解析）直接閃退。
 * 2. Dialog 與 DropdownMenu（Popup）會建立新的 Android Window 並讀取 Activity 原生 Resources，
 *    覆蓋 LocalContext 無法作用於彈窗與下拉選單，造成語系分裂（主畫面中文、彈窗與排序英文）。
 * 因此改於 MainActivity.attachBaseContext() 包裝基底 Context，確保整個 Activity 與所有
 * Dialog／DropdownMenu 共享一致語系，同時保留完整的 ComponentActivity 生命週期與 Launcher 能力。
 */
object LocaleHelper {
    private const val PREFS_NAME = "app_locale_prefs"
    private const val KEY_LANGUAGE_TAG = "selected_language_tag"

    fun toLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.ZH_TW -> Locale.TRADITIONAL_CHINESE
        AppLanguage.EN -> Locale.ENGLISH
    }

    /**
     * 同步讀取使用者偏好語系（預設繁體中文 zh-TW），供 attachBaseContext 於 onCreate 前呼叫。
     */
    fun getSavedLanguage(context: Context): AppLanguage {
        val saved = runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE_TAG, null)
        }.getOrNull()
        if (!saved.isNullOrBlank()) {
            return AppLanguage.fromTag(saved)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sysAppTag = runCatching {
                context.getSystemService(LocaleManager::class.java)
                    ?.applicationLocales
                    ?.toLanguageTags()
            }.getOrNull()
            if (!sysAppTag.isNullOrBlank()) {
                return AppLanguage.fromTag(sysAppTag)
            }
        }
        return AppLanguage.ZH_TW
    }

    /**
     * 同步寫入語系偏好（使用 commit 確保 recreate 後 attachBaseContext 立即讀到最新語系）。
     */
    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_TAG, language.tag)
            .commit()
    }

    /**
     * 包裝 Context 套用目標語系（供 MainActivity.attachBaseContext 與背景 Notification Worker 使用）。
     */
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

    /**
     * 套用新語系至系統 Per-App LocaleManager 並觸發 Activity 重建以全面同步主畫面、Dialog 與 DropdownMenu。
     */
    fun applyLanguageAndRecreate(activity: Activity, language: AppLanguage) {
        saveLanguage(activity, language)
        Locale.setDefault(toLocale(language))

        var systemWillRecreate = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = activity.getSystemService(LocaleManager::class.java)
                if (lm != null) {
                    val prevTags = lm.applicationLocales.toLanguageTags()
                    if (!prevTags.equals(language.tag, ignoreCase = true)) {
                        lm.applicationLocales = LocaleList.forLanguageTags(language.tag)
                        systemWillRecreate = true
                    }
                }
            }
        }
        if (!systemWillRecreate) {
            activity.recreate()
        }
    }
}
