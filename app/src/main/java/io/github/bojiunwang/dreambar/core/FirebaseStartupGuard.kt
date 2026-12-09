package io.github.bojiunwang.dreambar.core

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * 檔案層級：Core / Firebase 啟動防呆與安全存取守衛
 * 套用模式：Facade Pattern + Null Object / Graceful Degradation
 * 原生 API：`com.google.firebase.FirebaseApp`、`FirebaseAuth`、`FirebaseFirestore`
 *
 * 為什麼這樣設計（Why）：
 * 當專案未附帶 `app/google-services.json`（例如開源貢獻者本機建置、無 Secret 的 CI 測試包、或 Robolectric 單元測試）時，
 * `FirebaseApp.initializeApp(context)` 會回傳 `null`；若各處直接呼叫 `Firebase.auth` 或 `FirebaseFirestore.getInstance()`，
 * 將在冷啟動瞬間拋出 `IllegalStateException: Default FirebaseApp is not initialized` 導致閃退。
 * 透過統一守衛函式確保：
 * 1. 先嘗試冪等初始化 `FirebaseApp`；失敗或未設定時安全回傳 `false` / `null` 而不中斷 App 啟動。
 * 2. 讓 App 優雅降級為「純本機 Room SQLite 訪客模式」，同時確保 `CrashReporter` 與 `AppCheck` 不會在未就緒前誤觸發例外。
 */
object FirebaseStartupGuard {

    private const val TAG = "FirebaseStartupGuard"

    /**
     * 確保 `FirebaseApp` 已完成初始化；若缺少設定（如無 `google-services.json`）或初始化失敗，
     * 僅記錄警告並回傳 `false`，絕不拋出例外。
     */
    fun ensureFirebaseInitialized(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        val alreadyReady = runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }
            .getOrDefault(false)
        if (alreadyReady) return true

        return try {
            val initialized = FirebaseApp.initializeApp(appContext)
            initialized != null && FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (t: Throwable) {
            try {
                Log.w(TAG, "FirebaseApp initialization skipped or failed: ${t.message}")
            } catch (_: Throwable) {
            }
            false
        }
    }

    /**
     * 檢查預設 `FirebaseApp` 目前是否已就緒（供不持有 `Context` 的 Facade／Auth 呼叫端防呆）。
     */
    fun isFirebaseInitialized(): Boolean =
        runCatching { FirebaseApp.getInstance() }.isSuccess

    /**
     * 安全取得 `FirebaseAuth`；若 Firebase 未初始化則回傳 `null`。
     */
    fun safeFirebaseAuth(): FirebaseAuth? {
        if (!isFirebaseInitialized()) return null
        return runCatching { Firebase.auth }.getOrNull()
    }

    /**
     * 安全取得具名 `FirebaseFirestore` 實例；若 Firebase 未初始化或資料庫 ID 遺失則回傳 `null`。
     */
    fun safeFirebaseFirestore(context: Context, databaseIdResId: Int): FirebaseFirestore? {
        val appContext = context.applicationContext ?: context
        if (!ensureFirebaseInitialized(appContext)) return null
        val databaseId = runCatching { appContext.getString(databaseIdResId).trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return runCatching { FirebaseFirestore.getInstance(databaseId) }.getOrNull()
    }
}
