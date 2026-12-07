package io.github.bojiunwang.dreambar.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import io.github.bojiunwang.dreambar.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 檔案層級：Core / 系統基礎設施層
 * 套用模式：Facade Pattern（封裝 Firebase App Check 初始化與 AI 前置 reCAPTCHA 驗證）
 * 原生 API：SharedPreferences（同步 commit）、Android Intent Extras、Firebase App Check（reCAPTCHA Enterprise）
 *
 * 為什麼這樣設計（Why）：
 * 1. Firebase AI Logic 在每一次 Gemini 請求前都會驗證 App Check 憑證。
 * 2. 在 AI Studio 模擬器／自動化測試環境（Debug + Intent 帶入 `FIREBASE_APPCHECK_DEBUG_TOKEN`）中，
 *    必須於 MainActivity.onCreate() 最前端以同步 commit() 寫入除錯金鑰並安裝 Debug Provider；
 *    在正式版 Release APK（以及實機未帶 Debug Token 的 Debug APK）中，一律安裝
 *    `RecaptchaAppCheckProviderFactory` 使用 Google reCAPTCHA Enterprise 進行裝置安全驗證。
 * 3. 每次呼叫 Gemini AI 前，透過 `verifyAppCheckBeforeAiCall()` 主動先完成 reCAPTCHA / App Check
 *    權杖驗證，未通過即中止呼叫，避免無效或未驗證請求打到模型端點。
 */
private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val TOKEN_EXPIRY_SAFETY_BUFFER_MS = 60_000L
private const val FALLBACK_SESSION_TTL_MS = 30 * 60_000L

@Volatile
private var verifiedSessionExpireAtMs: Long = 0L

/**
 * 同一次開啟 App 期間若已通過 reCAPTCHA / App Check 驗證且權杖尚未接近過期，即不重複驗證。
 */
fun hasValidSessionAppCheck(nowMs: Long = System.currentTimeMillis()): Boolean =
    verifiedSessionExpireAtMs > 0L && nowMs < (verifiedSessionExpireAtMs - TOKEN_EXPIRY_SAFETY_BUFFER_MS)

/**
 * 清除本次 App 執行期間的驗證快取（例如收到 403 / App Check 錯誤時強制下次重新驗證）。
 */
fun invalidateSessionAppCheck() {
    verifiedSessionExpireAtMs = 0L
}

/**
 * AI 呼叫前置 reCAPTCHA / Firebase App Check 安全驗證失敗時拋出的明確例外。
 */
class AppCheckVerificationException(
    val detailMessage: String,
    cause: Throwable? = null
) : IllegalStateException(detailMessage, cause)

/**
 * 初始化 FirebaseApp 與 Firebase App Check，必須於 MainActivity.onCreate() 最前端、
 * 任何 Firebase / ViewModel / setContent 之前呼叫。
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. 確保 FirebaseApp 已初始化
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val siteKey = resolveRecaptchaSiteKey(context)

        if (BuildConfig.DEBUG) {
            // 2. Debug 建置：優先檢查啟動 Intent 或既有偏好中的 AI Studio Debug Token
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )

            if (!debugToken.isNullOrEmpty()) {
                // 必須使用 commit() 同步寫入，確保 DebugAppCheckProviderFactory 立即讀取到正確金鑰
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed (intent debug token).")
            } else if (!prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()) {
                // Activity 重建（如切換語系／主題）時沿用先前注入的除錯金鑰
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed (persisted debug token).")
            } else if (siteKey != null) {
                // 實機直接安裝的 Debug APK 未帶除錯金鑰：改以 reCAPTCHA Enterprise 驗證，避免未註冊 UUID 報錯
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (debug build without debug token).")
            } else {
                Log.w(TAG, "No debug token or recaptcha_site_key found; falling back to DebugAppCheckProviderFactory.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            }
        } else {
            // 3. Release 建置：一律安裝 reCAPTCHA Enterprise App Check Provider
            if (siteKey != null) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource missing or blank in Release build.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * 呼叫 Gemini AI 前強制執行 reCAPTCHA / Firebase App Check 權杖驗證。
 * - 同一次開啟 App 期間若權杖仍有效，直接放行不重複驗證。
 * - 若尚未驗證或快取失效，會向 reCAPTCHA Enterprise 取得新權杖並記錄有效期限；
 *   若仍失敗則拋出 [AppCheckVerificationException]，絕不放行未驗證請求呼叫 AI。
 */
suspend fun verifyAppCheckBeforeAiCall(timeoutMs: Long = 12_000L): String {
    if (hasValidSessionAppCheck()) {
        return "session-verified"
    }

    val appCheck = try {
        FirebaseAppCheck.getInstance()
    } catch (e: Exception) {
        invalidateSessionAppCheck()
        throw AppCheckVerificationException(
            detailMessage = e.localizedMessage ?: "Firebase App Check unavailable",
            cause = e
        )
    }

    val firstAttempt = try {
        withTimeout(timeoutMs) { appCheck.getAppCheckToken(false).awaitResult() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        try {
            Log.w(TAG, "Cached App Check token fetch failed; forcing reCAPTCHA refresh", e)
        } catch (_: Throwable) {
        }
        null
    }
    val firstToken = firstAttempt?.token
    if (!firstToken.isNullOrBlank()) {
        verifiedSessionExpireAtMs = firstAttempt.expireTimeMillis
            .takeIf { it > System.currentTimeMillis() }
            ?: (System.currentTimeMillis() + FALLBACK_SESSION_TTL_MS)
        return firstToken
    }

    val refreshedAttempt = try {
        withTimeout(timeoutMs) { appCheck.getAppCheckToken(true).awaitResult() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        invalidateSessionAppCheck()
        try {
            Log.e(TAG, "reCAPTCHA App Check verification failed on force refresh", e)
        } catch (_: Throwable) {
        }
        throw AppCheckVerificationException(
            detailMessage = e.localizedMessage ?: "reCAPTCHA verification failed",
            cause = e
        )
    }

    val verifiedToken = refreshedAttempt.token
    if (verifiedToken.isBlank()) {
        invalidateSessionAppCheck()
        throw AppCheckVerificationException("reCAPTCHA returned an empty App Check token")
    }
    verifiedSessionExpireAtMs = refreshedAttempt.expireTimeMillis
        .takeIf { it > System.currentTimeMillis() }
        ?: (System.currentTimeMillis() + FALLBACK_SESSION_TTL_MS)
    return verifiedToken
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return context.getString(resId).trim().takeIf { it.isNotEmpty() }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) {
            cont.resume(result)
        }
    }
    addOnFailureListener { exception ->
        if (cont.isActive) {
            cont.resumeWithException(exception)
        }
    }
    addOnCanceledListener {
        if (cont.isActive) {
            cont.cancel()
        }
    }
}
