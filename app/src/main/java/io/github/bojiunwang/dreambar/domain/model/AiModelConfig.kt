package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.StateFlow

/**
 * 檔案層級：Domain / AI 模型與思考等級設定契約（純 Kotlin 領域層）
 * 套用模式：Value Object + Strategy / Provider Interface（DIP 依賴反轉）
 * 原生 API：無（故意隔離 Firebase Remote Config 與 Firebase AI Logic 實作細節）
 *
 * 為什麼這樣設計（Why）：
 * 過去 `FirebaseDreamSpriteAdvisor` 與帳單解析器各自把模型名稱（如 `gemini-4-hydrogen`）、
 * `ThinkingLevel` 與逾時毫秒數寫死在 Data 層常數中；未來只要 Google 推出新模型或舊模型除役，
 * 每個呼叫端都得逐一改碼並重新發版 APK。
 * 將設定抽成 Domain 層的 `AiModelConfig` 與 `AiModelConfigProvider` 介面後：
 * 1. 所有 AI 功能共用同一份設定來源與防呆規則（不重複造輪子）。
 * 2. 單元測試可直接注入假實作，無須啟動 Firebase 環境。
 * 3. 若未來要從 Firebase Remote Config 切換至其他設定來源，呼叫端完全無須修改。
 */

/**
 * 對應 Firebase AI Logic 思考深度的純領域列舉。
 *
 * 新手重點：將外部 SDK 的 `ThinkingLevel` 隔離在 Data 層做映射，
 * 可避免 Domain 層與單元測試直接相依於特定版本 Firebase 套件。
 */
enum class AiThinkingLevel {
    MINIMAL,
    LOW,
    MEDIUM,
    HIGH;

    companion object {
        /**
         * 將遠端字串安全解析為 [AiThinkingLevel]，支援忽略大小寫與前後空白；
         * 若遇到空值或未知字串，安全回退至 [fallback] 避免因雲端誤填導致閃退。
         */
        fun fromConfigString(raw: String?, fallback: AiThinkingLevel): AiThinkingLevel {
            val normalized = raw?.trim()?.uppercase().orEmpty()
            if (normalized.isEmpty()) return fallback
            return entries.firstOrNull { it.name == normalized } ?: fallback
        }
    }
}

/**
 * 應用程式共用之 Gemini AI 呼叫設定（含主模型、備援模型、思考等級與逾時保護）。
 *
 * 標註 `@Immutable` 可提示 Compose 編譯器此資料類別建立後不會變動，避免不必要的重組。
 */
@Immutable
data class AiModelConfig(
    val primaryModel: String,
    val primaryThinkingLevel: AiThinkingLevel,
    val fallbackModel: String,
    val fallbackThinkingLevel: AiThinkingLevel,
    val primaryTimeoutMs: Long,
    val fallbackTimeoutMs: Long
) {
    companion object {
        const val DEFAULT_PRIMARY_MODEL = "gemini-helium"
        val DEFAULT_PRIMARY_THINKING_LEVEL = AiThinkingLevel.MEDIUM
        const val DEFAULT_FALLBACK_MODEL = "gemini-3.5-flash-lite"
        val DEFAULT_FALLBACK_THINKING_LEVEL = AiThinkingLevel.MINIMAL
        const val DEFAULT_PRIMARY_TIMEOUT_MS = 25_000L
        const val DEFAULT_FALLBACK_TIMEOUT_MS = 35_000L

        const val MIN_TIMEOUT_MS = 5_000L
        const val MAX_TIMEOUT_MS = 120_000L

        private const val VALID_MODEL_PREFIX = "gemini-"

        /** 出廠預設設定（離線啟動、無 `google-services.json` 或遠端值不合法時皆回退至此）。 */
        val DEFAULT = AiModelConfig(
            primaryModel = DEFAULT_PRIMARY_MODEL,
            primaryThinkingLevel = DEFAULT_PRIMARY_THINKING_LEVEL,
            fallbackModel = DEFAULT_FALLBACK_MODEL,
            fallbackThinkingLevel = DEFAULT_FALLBACK_THINKING_LEVEL,
            primaryTimeoutMs = DEFAULT_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = DEFAULT_FALLBACK_TIMEOUT_MS
        )

        /**
         * 清理並驗證來自遠端的原始參數，產出保證可用的 [AiModelConfig]。
         *
         * 關鍵防呆：
         * - 模型名稱必須非空且以 `gemini-` 開頭，避免誤填錯字或空字串讓全部 AI 請求 404。
         * - 逾時毫秒數若為空值或小於等於 0，回退至預設值；其餘限制在 5～120 秒合理區間內。
         */
        fun resolve(
            primaryModel: String?,
            primaryThinkingLevel: String?,
            fallbackModel: String?,
            fallbackThinkingLevel: String?,
            primaryTimeoutMs: Long?,
            fallbackTimeoutMs: Long?
        ): AiModelConfig {
            return AiModelConfig(
                primaryModel = sanitizeModelName(primaryModel, DEFAULT_PRIMARY_MODEL),
                primaryThinkingLevel = AiThinkingLevel.fromConfigString(
                    raw = primaryThinkingLevel,
                    fallback = DEFAULT_PRIMARY_THINKING_LEVEL
                ),
                fallbackModel = sanitizeModelName(fallbackModel, DEFAULT_FALLBACK_MODEL),
                fallbackThinkingLevel = AiThinkingLevel.fromConfigString(
                    raw = fallbackThinkingLevel,
                    fallback = DEFAULT_FALLBACK_THINKING_LEVEL
                ),
                primaryTimeoutMs = sanitizeTimeout(primaryTimeoutMs, DEFAULT_PRIMARY_TIMEOUT_MS),
                fallbackTimeoutMs = sanitizeTimeout(fallbackTimeoutMs, DEFAULT_FALLBACK_TIMEOUT_MS)
            )
        }

        private fun sanitizeModelName(raw: String?, fallback: String): String {
            val trimmed = raw?.trim().orEmpty()
            return if (trimmed.startsWith(VALID_MODEL_PREFIX) && trimmed.length > VALID_MODEL_PREFIX.length) {
                trimmed
            } else {
                fallback
            }
        }

        private fun sanitizeTimeout(raw: Long?, fallback: Long): Long {
            if (raw == null || raw <= 0L) return fallback
            return raw.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
        }
    }
}

/**
 * 標識目前生效中的 AI 模型設定來源，供設定頁向使用者與開發者清楚呈現。
 *
 * 新手重點：區分「雲端已下發（`REMOTE`）」與「使用內建預設（`BUNDLED_DEFAULT`）」，
 * 可避免「有連網但 Firebase Console 還沒建立對應參數」時被誤判為雲端已生效。
 */
enum class AiModelConfigSource {
    REMOTE,
    BUNDLED_DEFAULT,
    UNINITIALIZED
}

/**
 * 對應 Firebase Remote Config 上次雲端抓取狀態的純領域列舉。
 */
enum class AiModelFetchStatus {
    SUCCESS,
    NO_FETCH_YET,
    FAILURE,
    THROTTLED,
    UNAVAILABLE
}

/**
 * 供設定頁與診斷邏輯觀察的 AI 模型設定完整快照。
 */
@Immutable
data class AiModelConfigSnapshot(
    val config: AiModelConfig = AiModelConfig.DEFAULT,
    val source: AiModelConfigSource = AiModelConfigSource.UNINITIALIZED,
    val lastFetchStatus: AiModelFetchStatus = AiModelFetchStatus.UNAVAILABLE,
    val lastFetchTimeMillis: Long = 0L,
    val isRefreshing: Boolean = false
)

/**
 * 手動執行「立即同步 AI 設定」的結果回傳物件。
 */
@Immutable
data class AiModelConfigRefreshResult(
    val snapshot: AiModelConfigSnapshot,
    val activatedNewConfig: Boolean,
    val errorMessage: String? = null
)

/**
 * AI 模型設定提供者介面。
 *
 * 由 Data 層的 `FirebaseAiModelConfigProvider` 實作，讓所有呼叫 Firebase AI Logic 的服務
 * 能在每次建立請求時動態讀取最新生效的模型設定，並讓設定頁透過 `StateFlow` 即時反映同步狀態。
 */
interface AiModelConfigProvider {
    val configSnapshot: StateFlow<AiModelConfigSnapshot>
    fun currentConfig(): AiModelConfig
    suspend fun refreshNow(): AiModelConfigRefreshResult
}
