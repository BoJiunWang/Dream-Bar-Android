package io.github.bojiunwang.dreambar.data.remote

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import io.github.bojiunwang.dreambar.BuildConfig
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AiThinkingLevel
import java.util.concurrent.atomic.AtomicBoolean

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

    /**
     * 啟動 Remote Config 預設值載入、雲端抓取與即時更新監聽。
     * 應於 `MainActivity.onCreate()` 且 `configureAppCheck()` 完成後呼叫。
     */
    fun initialize(context: Context) {
        if (!FirebaseStartupGuard.ensureFirebaseInitialized(context)) return
        if (!initialized.compareAndSet(false, true)) return

        try {
            val remoteConfig = Firebase.remoteConfig
            val configSettings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 60L else 3600L
            }
            remoteConfig.setConfigSettingsAsync(configSettings)
            remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
            remoteConfig.fetchAndActivate()
            // 即時監聽：僅當 AI 模型相關鍵值有異動時啟用最新設定，避免無謂觸發 activate
            remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
                override fun onUpdate(configUpdate: ConfigUpdate) {
                    if (configUpdate.updatedKeys.any { it in ALL_KEYS }) {
                        remoteConfig.activate()
                    }
                }

                override fun onError(error: FirebaseRemoteConfigException) {
                    safeLogWarning("Remote Config realtime update error (${error.code}): ${error.message}")
                }
            })
        } catch (t: Throwable) {
            // 初始化失敗時重置旗標，讓後續重試有機會重新連線；同時不中斷 App 啟動
            initialized.set(false)
            safeLogWarning("Firebase Remote Config initialization skipped: ${t.message}")
        }
    }

    /**
     * 讀取目前生效中的 AI 模型設定。
     * 每次建立 AI 請求前即時讀取，確保剛 `activate()` 的新模型能立即套用。
     */
    override fun currentConfig(): AiModelConfig {
        if (!FirebaseStartupGuard.isFirebaseInitialized()) return AiModelConfig.DEFAULT
        return runCatching {
            val remoteConfig = Firebase.remoteConfig
            AiModelConfig.resolve(
                primaryModel = remoteConfig.getString(KEY_PRIMARY_MODEL),
                primaryThinkingLevel = remoteConfig.getString(KEY_PRIMARY_THINKING_LEVEL),
                fallbackModel = remoteConfig.getString(KEY_FALLBACK_MODEL),
                fallbackThinkingLevel = remoteConfig.getString(KEY_FALLBACK_THINKING_LEVEL),
                primaryTimeoutMs = remoteConfig.getLong(KEY_PRIMARY_TIMEOUT_MS),
                fallbackTimeoutMs = remoteConfig.getLong(KEY_FALLBACK_TIMEOUT_MS)
            )
        }.getOrElse { error ->
            safeLogWarning("Failed to read Remote Config AI values; falling back to default: ${error.message}")
            AiModelConfig.DEFAULT
        }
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

        /** 供全 App 各 AI 服務預設共用的單例轉接器。 */
        val shared: FirebaseAiModelConfigProvider = FirebaseAiModelConfigProvider()
    }
}
