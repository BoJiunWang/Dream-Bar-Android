package io.github.bojiunwang.dreambar.core

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import io.github.bojiunwang.dreambar.BuildConfig
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 檔案層級：Core / Firebase Crashlytics 崩潰與非致命異常回報封裝層
 * 套用模式：Facade Pattern（安全包裝 Crashlytics API，避免 Robolectric / 無網路／無設定檔環境初始化異常）
 * 原生 API：Firebase Crashlytics (BOM 35.2.0)
 *
 * 為什麼這樣設計（Why）：
 * 集中管理 Crashlytics 開關、自訂診斷鍵值（版本號、主題、語系、同步模式）與非致命例外紀錄，
 * 所有呼叫先檢查 `FirebaseStartupGuard` 再以 `try/catch` 防護，確保單元測試、無 `google-services.json` 建置與冷啟動階段穩定運作。
 */
object CrashReporter {

    private val initialized = AtomicBoolean(false)

    fun initialize(context: Context? = null) {
        val ready = if (context != null) {
            FirebaseStartupGuard.ensureFirebaseInitialized(context)
        } else {
            FirebaseStartupGuard.isFirebaseInitialized()
        }
        if (!ready) return
        if (!initialized.compareAndSet(false, true)) return
        try {
            val crashlytics = Firebase.crashlytics
            crashlytics.isCrashlyticsCollectionEnabled = true
            crashlytics.setCustomKey("app_version_name", BuildConfig.VERSION_NAME)
            crashlytics.setCustomKey("app_version_code", BuildConfig.VERSION_CODE)
            crashlytics.setCustomKey("is_debug_build", BuildConfig.DEBUG)
        } catch (_: Throwable) {
            initialized.set(false)
        }
    }

    fun setUserContext(uid: String?, isSignedIn: Boolean) {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) return
        try {
            val crashlytics = Firebase.crashlytics
            crashlytics.setUserId(uid ?: "guest")
            crashlytics.setCustomKey("auth_mode", if (isSignedIn) "google_cloud" else "local_guest")
        } catch (_: Throwable) {
        }
    }

    fun setUiContext(themeMode: String, languageTag: String) {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) return
        try {
            val crashlytics = Firebase.crashlytics
            crashlytics.setCustomKey("theme_mode", themeMode)
            crashlytics.setCustomKey("language_tag", languageTag)
        } catch (_: Throwable) {
        }
    }

    fun log(message: String) {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) return
        try {
            Firebase.crashlytics.log(message)
        } catch (_: Throwable) {
        }
    }

    fun recordNonFatal(tag: String, throwable: Throwable) {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) return
        try {
            val crashlytics = Firebase.crashlytics
            crashlytics.log("[$tag] ${throwable.message ?: throwable::class.simpleName}")
            crashlytics.recordException(throwable)
        } catch (_: Throwable) {
        }
    }
}
