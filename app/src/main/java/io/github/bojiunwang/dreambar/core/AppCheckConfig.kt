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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 檔案層級：Core / 系統基礎設施層
 * 套用模式：Facade Pattern（封裝 Firebase App Check 初始化與 AI 前置 reCAPTCHA 驗證）
 * 原生 API：SharedPreferences（同步 commit）、Android Intent Extras、Firebase App Check（reCAPTCHA Enterprise）
 *
 * 為什麼這樣設計（Why）：
 * 1. Firebase AI Logic 在每一次 Gemini 請求前都會驗證 App Check 憑證（後端強制驗證）。
 * 2. 前端 `configureAppCheck()` 透過 `AtomicBoolean` 確保每個 App 行程僅安裝一次 ProviderFactory，
 *    避免 Activity 重建（切換主題、語系或旋轉）重複安裝重設內部狀態。
 * 3. `verifyAppCheckBeforeAiCall()` 僅呼叫 `getAppCheckToken(false)` 信任 SDK 快取與自動續期，
 *    不再於失敗時立刻強制 `getAppCheckToken(true)` 觸發 Google reCAPTCHA 退避鎖定（Too many attempts.），
 *    並在遭遇限流錯誤時啟動前端冷卻防護，避免連點重試加深鎖定時間。
 */
private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val TOKEN_EXPIRY_SAFETY_BUFFER_MS = 60_000L
private const val FALLBACK_SESSION_TTL_MS = 30 * 60_000L
private const val RATE_LIMIT_COOLDOWN_MS = 60_000L

private val providerInstalled = AtomicBoolean(false)

@Volatile
private var verifiedSessionExpireAtMs: Long = 0L

@Volatile
private var rateLimitCooldownUntilMs: Long = 0L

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

internal fun remainingRateLimitCooldownSeconds(nowMs: Long = System.currentTimeMillis()): Long {
    val remainingMs = rateLimitCooldownUntilMs - nowMs
    return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L) else 0L
}

internal fun recordRateLimitCooldown(
    nowMs: Long = System.currentTimeMillis(),
    cooldownMs: Long = RATE_LIMIT_COOLDOWN_MS
) {
    rateLimitCooldownUntilMs = nowMs + cooldownMs.coerceAtLeast(1_000L)
}

internal fun clearRateLimitCooldown() {
    rateLimitCooldownUntilMs = 0L
}

internal fun isAppCheckRateLimitError(throwable: Throwable?): Boolean {
    return generateSequence(throwable) { it.cause }.any { err ->
        val msg = err.message.orEmpty().lowercase()
        "too many attempts" in msg ||
            "too many requests" in msg ||
            "rate limit" in msg ||
            "quota" in msg ||
            "429" in msg
    }
}

/**
 * AI 呼叫前置 reCAPTCHA / Firebase App Check 安全驗證失敗時拋出的明確例外。
 */
class AppCheckVerificationException(
    val detailMessage: String,
    cause: Throwable? = null,
    val cooldownSeconds: Long = 0L
) : IllegalStateException(detailMessage, cause)

/**
 * 初始化 FirebaseApp 與 Firebase App Check，必須於 MainActivity.onCreate() 最前端、
 * 任何 Firebase / ViewModel / setContent 之前呼叫。
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. 確保 FirebaseApp 已初始化（缺 google-services.json 時安全略過，不觸發後續崩潰）
        if (!FirebaseStartupGuard.ensureFirebaseInitialized(context)) {
            try {
                Log.w(TAG, "Skipping Firebase App Check setup: FirebaseApp is not initialized.")
            } catch (_: Throwable) {
            }
            return
        }

        val debugToken = if (BuildConfig.DEBUG) intent?.getStringExtra(DEBUG_TOKEN_EXTRA) else null
        // 同一個 App 行程只安裝一次 ProviderFactory；僅在 Debug 模式收到新的 Intent Debug Token 時才允許覆寫
        if (!providerInstalled.compareAndSet(false, true) && debugToken.isNullOrEmpty()) {
            return
        }

        val siteKey = resolveRecaptchaSiteKey(context)

        if (BuildConfig.DEBUG) {
            // 2. Debug 建置：優先檢查啟動 Intent 或既有偏好中的 AI Studio Debug Token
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
 * 呼叫 Gemini AI 前強制執行 reCAPTCHA / Firebase App Check 權杖驗證（前端安全閘門）。
 * - 若仍處於限流冷卻期，立即快速失敗，避免連續重試延長 Google reCAPTCHA 退避鎖定。
 * - 同一次開啟 App 期間若權杖仍有效，直接放行不重複驗證。
 * - 只呼叫 `getAppCheckToken(false)` 尊重 SDK 快取與退避節流，絕不於失敗時強制 `getAppCheckToken(true)`。
 */
suspend fun verifyAppCheckBeforeAiCall(timeoutMs: Long = 12_000L): String {
    if (!FirebaseStartupGuard.isFirebaseInitialized()) {
        invalidateSessionAppCheck()
        throw AppCheckVerificationException("Firebase is not initialized; AI App Check unavailable")
    }
    if (hasValidSessionAppCheck()) {
        return "session-verified"
    }

    val remainingCooldown = remainingRateLimitCooldownSeconds()
    if (remainingCooldown > 0L) {
        CrashReporter.log("[AppCheckCooldown] blocked retry (${remainingCooldown}s remaining)")
        throw AppCheckVerificationException(
            detailMessage = "Too many attempts",
            cooldownSeconds = remainingCooldown
        )
    }

    val appCheck = try {
        FirebaseAppCheck.getInstance()
    } catch (e: Exception) {
        invalidateSessionAppCheck()
        CrashReporter.recordNonFatal("AppCheckUnavailable", e)
        throw AppCheckVerificationException(
            detailMessage = e.localizedMessage ?: "Firebase App Check unavailable",
            cause = e
        )
    }

    val tokenResult = try {
        withTimeout(timeoutMs) { appCheck.getAppCheckToken(false).awaitResult() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        invalidateSessionAppCheck()
        val rateLimited = isAppCheckRateLimitError(e)
        if (rateLimited) {
            recordRateLimitCooldown()
        }
        CrashReporter.recordNonFatal(
            if (rateLimited) "AppCheckRateLimited" else "AppCheckTokenFetch",
            e
        )
        try {
            Log.e(TAG, "reCAPTCHA App Check verification failed (rateLimited=$rateLimited)", e)
        } catch (_: Throwable) {
        }
        throw AppCheckVerificationException(
            detailMessage = e.localizedMessage ?: "reCAPTCHA verification failed",
            cause = e,
            cooldownSeconds = if (rateLimited) RATE_LIMIT_COOLDOWN_MS / 1000L else 0L
        )
    }

    val verifiedToken = tokenResult.token
    if (verifiedToken.isBlank()) {
        invalidateSessionAppCheck()
        val emptyErr = IllegalStateException("reCAPTCHA returned an empty App Check token")
        CrashReporter.recordNonFatal("AppCheckEmptyToken", emptyErr)
        throw AppCheckVerificationException("reCAPTCHA returned an empty App Check token", emptyErr)
    }
    clearRateLimitCooldown()
    verifiedSessionExpireAtMs = tokenResult.expireTimeMillis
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
