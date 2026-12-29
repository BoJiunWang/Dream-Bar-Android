package io.github.bojiunwang.dreambar

import android.content.Context
import android.content.res.Resources
import androidx.credentials.CredentialManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.core.AppCheckVerificationException
import io.github.bojiunwang.dreambar.core.AuthManager
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.core.configureAppCheck
import io.github.bojiunwang.dreambar.core.verifyAppCheckBeforeAiCall
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreambar.data.repository.HybridLedgerRepository
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Firebase 啟動防呆與純本機降級單元測試
 * 套用模式：Graceful Degradation Contract Test（Robolectric + Room In-Memory）
 *
 * 為什麼這樣設計（Why）：
 * 驗證在沒有 `google-services.json` 或 `FirebaseApp` 尚未初始化的環境下：
 * 1. `FirebaseStartupGuard`、`CrashReporter`、`configureAppCheck`、`AuthManager` 與 `FirestoreLedgerDataSource.createOrNull`
 *    皆不會拋出 `IllegalStateException` 導致冷啟動閃退。
 * 2. `HybridLedgerRepository` 在 `remote == null` 時可完整維持純本機 SQLite 讀寫與觀察運作。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseStartupGuardTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        com.google.firebase.FirebaseApp.getApps(context).toList().forEach { it.delete() }
    }

    /**
     * 模擬未附帶 `google-services.json` 時 `google_app_id` / `firestore_database_id` 缺失的 Context。
     */
    @Suppress("DEPRECATION")
    private fun contextWithoutFirebaseResources(): Context {
        val emptyResources = object : Resources(
            context.resources.assets,
            context.resources.displayMetrics,
            context.resources.configuration
        ) {
            override fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = 0
            override fun getString(id: Int): String = throw NotFoundException("Missing resource $id")
        }
        return object : android.content.ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun getResources(): Resources = emptyResources
        }
    }

    @Test
    fun `uninitialized Firebase does not crash guard, CrashReporter, AppCheck, or AuthManager`() = runBlocking {
        assertFalse(FirebaseStartupGuard.isFirebaseInitialized())
        assertNull(FirebaseStartupGuard.safeFirebaseAuth())

        // CrashReporter 所有公開方法在未初始化時皆須靜默安全略過
        CrashReporter.initialize()
        CrashReporter.setUserContext("guest", isSignedIn = false)
        CrashReporter.setUiContext("SYSTEM", "zh-TW")
        CrashReporter.log("startup check")
        CrashReporter.recordNonFatal("TestTag", IllegalStateException("test"))

        // 缺少 google-services.json 資源時：AppCheck 與 Firestore 工廠方法應安全降級不拋錯
        val unconfiguredContext = contextWithoutFirebaseResources()
        assertFalse(FirebaseStartupGuard.ensureFirebaseInitialized(unconfiguredContext))
        configureAppCheck(unconfiguredContext, null)
        assertNull(FirestoreLedgerDataSource.createOrNull(unconfiguredContext))

        // App Check 閘門在 Firebase 未就緒時應拋出可預期的 AppCheckVerificationException
        var appCheckThrown = false
        try {
            verifyAppCheckBeforeAiCall()
        } catch (_: AppCheckVerificationException) {
            appCheckThrown = true
        }
        assertTrue(appCheckThrown)

        // AuthManager 在 Firebase 未就緒時應觸發降級回呼而不崩潰
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val credentialManager = CredentialManager.create(context)
        try {
            var unauthCalled = false
            AuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = testScope,
                onAuthSuccess = {},
                onUnauthenticated = { unauthCalled = true }
            )
            assertTrue(unauthCalled)

            var authErrorMsg: String? = null
            AuthManager.onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                scope = testScope,
                onAuthSuccess = {},
                onAuthError = { msg -> authErrorMsg = msg }
            )
            assertTrue(!authErrorMsg.isNullOrBlank())

            val signOutCompleted = CompletableDeferred<Boolean>()
            AuthManager.signOut(
                credentialManager = credentialManager,
                scope = testScope,
                onSignOutComplete = { signOutCompleted.complete(true) }
            )
            assertTrue(withTimeout(5_000L) { signOutCompleted.await() })
        } finally {
            testScope.cancel()
        }
    }

    @Test
    fun `HybridLedgerRepository operates purely locally when remote is null`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = HybridLedgerRepository(dao = db.ledgerDao(), remote = null)
            val item = InstallmentItem(
                id = "local-only-1",
                itemName = "筆電",
                bankName = "玉山銀行",
                totalAmount = 30_000L,
                totalPeriods = 10,
                remainingPeriods = 8,
                amountPerPeriod = 3_000L,
                billingDay = 15,
                purchaseDate = "2026-10-01",
                category = "ELECTRONICS"
            )

            val upsertResult = repo.upsertInstallment(uid = null, item = item, isNew = true)
            assertTrue(upsertResult.isSuccess)
            val localItems = repo.observeLocalInstallments(uid = null).first()
            assertEquals(1, localItems.size)
            assertEquals("local-only-1", localItems.first().id)

            // 遠端觀察安全降級；無 Firebase 設定時訪客遷移仍可無損移轉至本機 uid scope（預設本機優先）
            assertTrue(repo.observeRemoteInstallmentsAndCache("uid-1").firstOrNull() == null)
            val migrateResult = repo.migrateGuestDataToCloud("uid-1")
            assertTrue(migrateResult.isSuccess)
            assertEquals(1, migrateResult.getOrThrow())
            assertTrue(repo.observeLocalInstallments(uid = null).first().isEmpty())
            assertEquals(listOf("local-only-1"), repo.observeLocalInstallments(uid = "uid-1").first().map { it.id })

            // 明確要求上傳至雲端的方法在 remote == null 時應安全回傳失敗
            assertTrue(repo.syncLocalLedgerToCloud("uid-1").isFailure)
            assertTrue(repo.syncLocalStatementRulesToCloud("uid-1").isFailure)
        } finally {
            db.close()
        }
    }
}
