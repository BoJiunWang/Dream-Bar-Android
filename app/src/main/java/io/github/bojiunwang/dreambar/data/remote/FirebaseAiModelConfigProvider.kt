package io.github.bojiunwang.dreambar.data.remote

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import io.github.bojiunwang.dreambar.BuildConfig
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigRefreshResult
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSnapshot
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AiThinkingLevel
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

/**
 * 檔案層級：Data / Firebase Remote Config 動態 AI 模型設定轉接層
 * 套用模式：Adapter Pattern + Graceful Degradation（比照 `CrashReporter` 守衛策略）
 * 原生 API：Firebase Remote Config (`Firebase.remoteConfig` + 即時監聽 `ConfigUpdateListener`)
 *
 * 為什麼這樣設計（Why）：
 * 1. Firebase AI Logic 官方不建議在正式 App 使用 `-latest` 模型別名，且不允許省略 `modelName`。
 *    改用 Firebase Remote Config 管理主／備援模型與 `ThinkingLevel` 後，日後切換模型或調整逾時
 *    只需要在 Firebase Console 發布新參數即可熱更新，無須修改程式碼或重新上架 APK。
 * 2. 所有存取前皆先檢查 `FirebaseStartupGuard`，確保缺少 `google-services.json`（開源建置、CI）
 *    或處於 Robolectric 單元測試環境時能優雅降級回 [AiModelConfig.DEFAULT]（`gemini-helium` + `MEDIUM`），
 *    不會拋出未初始化例外。
 */

/**
 * 將純領域的 [AiThinkingLevel] 映射為 Firebase AI Logic SDK 的 [ThinkingLevel]。
 *
 * 集中定義於 Data 層可讓小精靈與帳單解析器等所有 AI 服務共用同一份轉換邏輯。
 */
fun AiThinkingLevel.toFirebaseThinkingLevel(): ThinkingLevel = when (this) {
    AiThinkingLevel.MINIMAL -> ThinkingLevel.MINIMAL
    AiThinkingLevel.LOW -> ThinkingLevel.LOW
    AiThinkingLevel.MEDIUM -> ThinkingLevel.MEDIUM
    AiThinkingLevel.HIGH -> ThinkingLevel.HIGH
}

/**
 * 以 Firebase Remote Config 實作的 [AiModelConfigProvider]。
 *
 * 新手重點：
 * - `setDefaultsAsync(R.xml.remote_config_defaults)` 會在尚未連上雲端前提供出廠預設值。
 * - `minimumFetchIntervalInSeconds` 在 Debug 設為 60 秒方便開發測試，Release 設為 3600 秒（1 小時）避免過度請求。
 * - `addOnConfigUpdateListener` 可在 Console 發布更新後自動呼叫 `activate()`，下次 AI 呼叫立即套用新模型。
 */
class FirebaseAiModelConfigProvider : AiModelConfigProvider {

    // 以 AtomicBoolean 確保冷啟動與 Activity 重建期間只初始化與註冊監聽器一次
    private val initialized = AtomicBoolean(false)

    // 以 StateFlow 對外暴露設定來源、生效模型與上次同步狀態，供設定頁響應式更新
    private val _configSnapshot = MutableStateFlow(AiModelConfigSnapshot())
    override val configSnapshot: StateFlow<AiModelConfigSnapshot> = _configSnapshot.asStateFlow()

    /**
     * 啟動 Remote Config 預設值載入、雲端抓取與即時更新監聽。
     * 應於 `MainActivity.onCreate()` 且 `configureAppCheck()` 完成後呼叫。
     */
    fun initialize(context: Context) {
        if (!FirebaseStartupGuard.ensureFirebaseInitialized(context)) {
            _configSnapshot.value = AiModelConfigSnapshot()
            return
        }
        if (!initialized.compareAndSet(false, true)) {
            refreshSnapshotFromFirebase()
            return
        }

        try {
            val remoteConfig = Firebase.remoteConfig
            val configSettings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 60L else 3600L
            }
            remoteConfig.setConfigSettingsAsync(configSettings)
            remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
                .addOnCompleteListener { refreshSnapshotFromFirebase() }
            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { refreshSnapshotFromFirebase() }
            // 即時監聽：僅當 AI 模型相關鍵值有異動時啟用最新設定並同步更新狀態快照
            remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
                override fun onUpdate(configUpdate: ConfigUpdate) {
                    if (configUpdate.updatedKeys.any { it in ALL_KEYS }) {
                        remoteConfig.activate()
                            .addOnCompleteListener { refreshSnapshotFromFirebase() }
                    }
                }

                override fun onError(error: FirebaseRemoteConfigException) {
                    safeLogWarning("Remote Config realtime update error (${error.code}): ${error.message}")
                    refreshSnapshotFromFirebase()
                }
            })
        } catch (t: Throwable) {
            // 初始化失敗時重置旗標，讓後續重試有機會重新連線；同時不中斷 App 啟動
            initialized.set(false)
            safeLogWarning("Firebase Remote Config initialization skipped: ${t.message}")
            _configSnapshot.value = AiModelConfigSnapshot()
        }
    }

    /**
     * 讀取目前生效中的 AI 模型設定。
     * 每次建立 AI 請求前即時讀取，確保剛 `activate()` 的新模型能立即套用。
     */
    override fun currentConfig(): AiModelConfig = refreshSnapshotFromFirebase(
        isRefreshing = _configSnapshot.value.isRefreshing
    ).config

    /**
     * 手動觸發雲端同步並更新 [configSnapshot]。
     *
     * 新手重點：
     * - Debug 建置以 `fetch(0L)` 略過節流，方便開發者在 Firebase Console 修改參數後一鍵即時驗收。
     * - Release 建置維持 `fetchAndActivate()`，遵守 1 小時最小抓取間隔避免觸發伺服器限流。
     */
    override suspend fun refreshNow(): AiModelConfigRefreshResult {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) {
            val snapshot = AiModelConfigSnapshot(isRefreshing = false)
            _configSnapshot.value = snapshot
            return AiModelConfigRefreshResult(snapshot = snapshot, activatedNewConfig = false)
        }

        _configSnapshot.update { it.copy(isRefreshing = true) }
        return try {
            val remoteConfig = Firebase.remoteConfig
            val activated = if (BuildConfig.DEBUG) {
                remoteConfig.fetch(0L).await()
                remoteConfig.activate().await()
            } else {
                remoteConfig.fetchAndActivate().await()
            }
            val updatedSnapshot = refreshSnapshotFromFirebase(isRefreshing = false)
            AiModelConfigRefreshResult(
                snapshot = updatedSnapshot,
                activatedNewConfig = activated
            )
        } catch (e: CancellationException) {
            _configSnapshot.update { it.copy(isRefreshing = false) }
            throw e
        } catch (t: Throwable) {
            safeLogWarning("Manual Remote Config refresh failed: ${t.message}")
            val fallbackSnapshot = refreshSnapshotFromFirebase(isRefreshing = false)
            AiModelConfigRefreshResult(
                snapshot = fallbackSnapshot,
                activatedNewConfig = false,
                errorMessage = t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: "Unknown error"
            )
        }
    }

    private fun refreshSnapshotFromFirebase(isRefreshing: Boolean = false): AiModelConfigSnapshot {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) {
            return AiModelConfigSnapshot(isRefreshing = false).also { _configSnapshot.value = it }
        }
        val snapshot = runCatching {
            val remoteConfig = Firebase.remoteConfig
            val config = AiModelConfig.resolve(
                primaryModel = remoteConfig.getString(KEY_PRIMARY_MODEL),
                primaryThinkingLevel = remoteConfig.getString(KEY_PRIMARY_THINKING_LEVEL),
                fallbackModel = remoteConfig.getString(KEY_FALLBACK_MODEL),
                fallbackThinkingLevel = remoteConfig.getString(KEY_FALLBACK_THINKING_LEVEL),
                primaryTimeoutMs = remoteConfig.getLong(KEY_PRIMARY_TIMEOUT_MS),
                fallbackTimeoutMs = remoteConfig.getLong(KEY_FALLBACK_TIMEOUT_MS)
            )
            val sources = ALL_KEYS.map { key -> remoteConfig.getValue(key).source }
            val info = remoteConfig.info
            AiModelConfigSnapshot(
                config = config,
                source = resolveConfigSource(sources = sources, firebaseReady = true),
                lastFetchStatus = mapFetchStatus(info.lastFetchStatus),
                lastFetchTimeMillis = info.fetchTimeMillis.coerceAtLeast(0L),
                isRefreshing = isRefreshing
            )
        }.getOrElse { error ->
            safeLogWarning("Failed to read Remote Config AI values; falling back to default: ${error.message}")
            AiModelConfigSnapshot(isRefreshing = isRefreshing)
        }
        _configSnapshot.value = snapshot
        return snapshot
    }

    private fun safeLogWarning(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "AiModelConfigProvider"

        const val KEY_PRIMARY_MODEL = "ai_primary_model"
        const val KEY_PRIMARY_THINKING_LEVEL = "ai_primary_thinking_level"
        const val KEY_FALLBACK_MODEL = "ai_fallback_model"
        const val KEY_FALLBACK_THINKING_LEVEL = "ai_fallback_thinking_level"
        const val KEY_PRIMARY_TIMEOUT_MS = "ai_primary_timeout_ms"
        const val KEY_FALLBACK_TIMEOUT_MS = "ai_fallback_timeout_ms"

        val ALL_KEYS: Set<String> = setOf(
            KEY_PRIMARY_MODEL,
            KEY_PRIMARY_THINKING_LEVEL,
            KEY_FALLBACK_MODEL,
            KEY_FALLBACK_THINKING_LEVEL,
            KEY_PRIMARY_TIMEOUT_MS,
            KEY_FALLBACK_TIMEOUT_MS
        )

        /**
         * 依各參數的實際來源判斷整體是否已吃到 Firebase 雲端值。
         * 只要至少一個 AI 設定鍵來自 `VALUE_SOURCE_REMOTE`，即視為雲端設定已生效。
         */
        internal fun resolveConfigSource(
            sources: Collection<Int>,
            firebaseReady: Boolean
        ): AiModelConfigSource {
            if (!firebaseReady) return AiModelConfigSource.UNINITIALIZED
            return if (sources.any { it == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE }) {
                AiModelConfigSource.REMOTE
            } else {
                AiModelConfigSource.BUNDLED_DEFAULT
            }
        }

        /**
         * 將 Firebase Remote Config 的上次抓取狀態常數轉為純領域列舉。
         */
        internal fun mapFetchStatus(status: Int): AiModelFetchStatus = when (status) {
            FirebaseRemoteConfig.LAST_FETCH_STATUS_SUCCESS -> AiModelFetchStatus.SUCCESS
            FirebaseRemoteConfig.LAST_FETCH_STATUS_NO_FETCH_YET -> AiModelFetchStatus.NO_FETCH_YET
            FirebaseRemoteConfig.LAST_FETCH_STATUS_FAILURE -> AiModelFetchStatus.FAILURE
            FirebaseRemoteConfig.LAST_FETCH_STATUS_THROTTLED -> AiModelFetchStatus.THROTTLED
            else -> AiModelFetchStatus.UNAVAILABLE
        }

        /** 供全 App 各 AI 服務預設共用的單例轉接器。 */
        val shared: FirebaseAiModelConfigProvider = FirebaseAiModelConfigProvider()
    }
}
