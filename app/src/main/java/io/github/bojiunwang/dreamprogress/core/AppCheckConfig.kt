package io.github.bojiunwang.dreamprogress.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import io.github.bojiunwang.dreamprogress.BuildConfig

/**
 * 檔案層級：Core / 系統基礎設施層
 * 套用模式：Facade Pattern（封裝 Firebase App Check 初始化流程）
 * 原生 API：SharedPreferences（同步 commit）、Android Intent Extras
 *
 * 為什麼這樣設計（Why）：
 * Firebase AI Logic 在每一次 Gemini 請求前都會驗證 App Check 憑證。
 * 在 Debug 與測試環境中，除錯權杖透過啟動 Intent 的 Extra 傳入，必須於 MainActivity.onCreate()
 * 最前端以同步 commit() 寫入，避免非同步 apply() 造成競態條件而引發 HTTP 403 錯誤。
 */
private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * 初始化 FirebaseApp 與 Firebase App Check，必須於 setContent 與任何 ViewModel 建立前呼叫。
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. 確保 FirebaseApp 已初始化
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            // 2. Debug 建置：從啟動 Intent 擷取 App Check Debug Token 並同步持久化
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // 必須使用 commit() 同步寫入，確保 DebugAppCheckProviderFactory 立即讀取到正確金鑰
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            // 3. Release 建置：安全查找 recaptcha_site_key 避免資源不存在時崩潰
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
