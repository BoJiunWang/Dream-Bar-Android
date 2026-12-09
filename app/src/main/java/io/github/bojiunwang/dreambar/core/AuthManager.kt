package io.github.bojiunwang.dreambar.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 檔案層級：Core / 身分驗證適配層
 * 套用模式：Adapter Pattern（封裝 Jetpack Credential Manager 與 Firebase Auth）
 * 原生 API：Android Jetpack Credential Manager、Google Identity Services
 *
 * 為什麼這樣設計（Why）：
 * Android 16 (API 36) 要求每個 GetCredentialRequest 僅攜帶單一憑證選項以確保底部工作表回應流暢；
 * 將靜默自動登入、互動式 Google 登入與 NonCancellable 登出清除邏輯集中封裝，
 * 避免 UI 層重複處理憑證解析與取消例外。
 */
object AuthManager {

    private const val TAG = "Auth"

    /**
     * 從任意 Context 安全尋找對應的 Activity（Credential Manager 互動式登入需要 Activity Context）。
     */
    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    /**
     * 動態解析 Google Services 外掛產生之 `default_web_client_id` 字串資源，
     * 避免在缺少 `google-services.json` 的本機建置或測試環境發生編譯期 `R.string` 找不到符號錯誤。
     */
    private fun resolveWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * 啟動時嘗試靜默自動登入（僅過濾已授權帳號，單一 Credential Option）。
     */
    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        val auth = FirebaseStartupGuard.safeFirebaseAuth() ?: run {
            onUnauthenticated()
            return
        }
        if (auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val activity = context.findActivity() ?: context
                val credential = credentialManager.getCredential(activity, request).credential
                if (credential is CustomCredential &&
                    credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    /**
     * 使用者主動點擊「使用 Google 登入」按鈕時觸發（僅使用 GetSignInWithGoogleOption）。
     */
    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit = {}
    ) {
        val auth = FirebaseStartupGuard.safeFirebaseAuth() ?: run {
            onAuthError("Firebase is not initialized; Google Sign-In is unavailable.")
            return
        }
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Unable to locate Activity context for Google Sign-In")
            return
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val credential = credentialManager.getCredential(activity, request).credential
                if (credential is CustomCredential &&
                    credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Sign in failed")
            }
        }
    }

    /**
     * 安全登出：以 NonCancellable 確保先清除 Credential Manager 狀態再登出 FirebaseAuth，
     * 防止畫面卸載中斷清理流程導致殘留監聽器報錯。
     */
    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        beforeFirebaseSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                val auth = FirebaseStartupGuard.safeFirebaseAuth()
                try {
                    beforeFirebaseSignOut()
                    if (auth != null) {
                        withTimeoutOrNull(3_000L) {
                            credentialManager.clearCredentialState(ClearCredentialStateRequest())
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    auth?.signOut()
                    onSignOutComplete()
                }
            }
        }
    }
}
