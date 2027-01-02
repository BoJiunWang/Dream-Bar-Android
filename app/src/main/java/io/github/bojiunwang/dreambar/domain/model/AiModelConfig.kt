package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.StateFlow

/**
 * 檔案層級：Domain / Firebase Server Prompt Templates 路由與逾時設定契約（純 Kotlin 領域層）
 * 套用模式：Value Object + Strategy / Provider Interface（DIP 依賴反轉）
 * 原生 API：無（故意隔離 Firebase Remote Config 與 Firebase AI Logic 實作細節）
 *
 * 為什麼這樣設計（Why）：
 * 導入 Firebase AI Logic Server Prompt Templates 後，模型名稱、ThinkingLevel、系統提示詞與 JSON Output Schema
 * 全部集中託管於 Firebase Console 雲端模板中；Firebase 官方建議將正式版模板上鎖（Lock），迭代時改建新版
 * Template ID（例如 `dream-sprite-structured-v2`）。
 * 透過 [AiModelConfig] 與 [AiModelConfigProvider]（由 Firebase Remote Config 實作）管理各功能的主／備援
 * Template ID 與分段逾時毫秒數，可達成：
 * 1. 未來升級 Prompt 或切換 Gemini 模型時，僅需在 Firebase Console 鎖定新模板並更新 Remote Config 參數，免發版生效。
 * 2. 保留「主模板（深度思考）→ 備援模板（快速回應）」自動容錯機制，避免單一模型逾時或限流影響使用者。
 * 3. 單元測試可直接注入假實作，無須啟動 Firebase 環境。
 */

/**
 * 應用程式共用之 Firebase Server Prompt Templates 路由、逾時、每日額度與緊急開關設定。
 *
 * 標註 `@Immutable` 可提示 Compose 編譯器此資料類別建立後不會變動，避免不必要的重組。
 */
@Immutable
data class AiModelConfig(
    val spriteScopedPrimaryTemplateId: String = DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
    val spriteScopedFallbackTemplateId: String = DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID,
    val spriteFollowUpPrimaryTemplateId: String = DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID,
    val spriteFollowUpFallbackTemplateId: String = DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID,
    val statementPrimaryTemplateId: String = DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
    val statementFallbackTemplateId: String = DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID,
    val primaryTimeoutMs: Long = DEFAULT_PRIMARY_TIMEOUT_MS,
    val fallbackTimeoutMs: Long = DEFAULT_FALLBACK_TIMEOUT_MS,
    val spriteMaxDailyWhispers: Int = DEFAULT_SPRITE_MAX_DAILY_WHISPERS,
    val spriteAiEnabled: Boolean = DEFAULT_SPRITE_AI_ENABLED,
    val statementParserAiEnabled: Boolean = DEFAULT_STATEMENT_PARSER_AI_ENABLED
) {
    companion object {
        const val DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID = "dream-sprite-scoped-v2"
        const val DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID = "dream-sprite-scoped-fallback-v2"
        const val DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID = "dream-sprite-followup-v1"
        const val DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID = "dream-sprite-followup-fallback-v1"
        const val DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID = "statement-parser-v1"
        const val DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID = "statement-parser-fallback-v1"
        const val DEFAULT_PRIMARY_TIMEOUT_MS = 25_000L
        const val DEFAULT_FALLBACK_TIMEOUT_MS = 35_000L
        const val DEFAULT_SPRITE_MAX_DAILY_WHISPERS = 10
        const val DEFAULT_SPRITE_AI_ENABLED = true
        const val DEFAULT_STATEMENT_PARSER_AI_ENABLED = true

        const val MIN_TIMEOUT_MS = 5_000L
        const val MAX_TIMEOUT_MS = 120_000L
        const val MIN_SPRITE_MAX_DAILY_WHISPERS = 1
        const val MAX_SPRITE_MAX_DAILY_WHISPERS = 50

        // Firebase Console Server Prompt Template ID 允許英數字開頭，並包含英數字、連字號與底線（長度 1..64）
        private val VALID_TEMPLATE_ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}$")

        /** 出廠預設模板路由與控制參數（離線啟動、無 `google-services.json` 或遠端值不合法時皆回退至此）。 */
        val DEFAULT = AiModelConfig(
            spriteScopedPrimaryTemplateId = DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
            spriteScopedFallbackTemplateId = DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID,
            spriteFollowUpPrimaryTemplateId = DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID,
            spriteFollowUpFallbackTemplateId = DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID,
            statementPrimaryTemplateId = DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
            statementFallbackTemplateId = DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID,
            primaryTimeoutMs = DEFAULT_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = DEFAULT_FALLBACK_TIMEOUT_MS,
            spriteMaxDailyWhispers = DEFAULT_SPRITE_MAX_DAILY_WHISPERS,
            spriteAiEnabled = DEFAULT_SPRITE_AI_ENABLED,
            statementParserAiEnabled = DEFAULT_STATEMENT_PARSER_AI_ENABLED
        )

        /**
         * 清理並驗證來自遠端的原始參數，產出保證可用的 [AiModelConfig]。
         *
         * 關鍵防護：
         * - Template ID 必須符合安全格式（無空白、無路徑斜線或特殊符號），避免誤填導致所有 AI 呼叫 404。
         * - 逾時毫秒數若為空值或小於等於 0，回退至預設值；其餘限制在 5～120 秒合理區間內。
         * - 每日小精靈對話額度若為空值或小於等於 0，回退至預設 10 次；其餘限制在 1～50 次避免極端值。
         */
        fun resolve(
            spriteScopedPrimaryTemplateId: String?,
            spriteScopedFallbackTemplateId: String?,
            spriteFollowUpPrimaryTemplateId: String?,
            spriteFollowUpFallbackTemplateId: String?,
            statementPrimaryTemplateId: String?,
            statementFallbackTemplateId: String?,
            primaryTimeoutMs: Long?,
            fallbackTimeoutMs: Long?,
            spriteMaxDailyWhispers: Int? = null,
            spriteAiEnabled: Boolean? = null,
            statementParserAiEnabled: Boolean? = null
        ): AiModelConfig {
            return AiModelConfig(
                spriteScopedPrimaryTemplateId = sanitizeTemplateId(
                    raw = spriteScopedPrimaryTemplateId,
                    fallback = DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID
                ),
                spriteScopedFallbackTemplateId = sanitizeTemplateId(
                    raw = spriteScopedFallbackTemplateId,
                    fallback = DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID
                ),
                spriteFollowUpPrimaryTemplateId = sanitizeTemplateId(
                    raw = spriteFollowUpPrimaryTemplateId,
                    fallback = DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID
                ),
                spriteFollowUpFallbackTemplateId = sanitizeTemplateId(
                    raw = spriteFollowUpFallbackTemplateId,
                    fallback = DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID
                ),
                statementPrimaryTemplateId = sanitizeTemplateId(
                    raw = statementPrimaryTemplateId,
                    fallback = DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
                ),
                statementFallbackTemplateId = sanitizeTemplateId(
                    raw = statementFallbackTemplateId,
                    fallback = DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID
                ),
                primaryTimeoutMs = sanitizeTimeout(primaryTimeoutMs, DEFAULT_PRIMARY_TIMEOUT_MS),
                fallbackTimeoutMs = sanitizeTimeout(fallbackTimeoutMs, DEFAULT_FALLBACK_TIMEOUT_MS),
                spriteMaxDailyWhispers = sanitizeMaxDailyWhispers(spriteMaxDailyWhispers),
                spriteAiEnabled = spriteAiEnabled ?: DEFAULT_SPRITE_AI_ENABLED,
                statementParserAiEnabled = statementParserAiEnabled ?: DEFAULT_STATEMENT_PARSER_AI_ENABLED
            )
        }

        private fun sanitizeTemplateId(raw: String?, fallback: String): String {
            val trimmed = raw?.trim().orEmpty()
            return if (VALID_TEMPLATE_ID_REGEX.matches(trimmed)) {
                trimmed
            } else {
                fallback
            }
        }

        private fun sanitizeTimeout(raw: Long?, fallback: Long): Long {
            if (raw == null || raw <= 0L) return fallback
            return raw.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
        }

        private fun sanitizeMaxDailyWhispers(raw: Int?): Int {
            if (raw == null || raw <= 0) return DEFAULT_SPRITE_MAX_DAILY_WHISPERS
            return raw.coerceIn(MIN_SPRITE_MAX_DAILY_WHISPERS, MAX_SPRITE_MAX_DAILY_WHISPERS)
        }
    }
}

/**
 * 標識目前生效中的 AI 模板路由設定來源，供設定頁向使用者與開發者清楚呈現。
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
 * 供設定頁與診斷邏輯觀察的 AI 模板路由設定完整快照。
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
 * 手動執行「立即同步雲端模板設定」的結果回傳物件。
 */
@Immutable
data class AiModelConfigRefreshResult(
    val snapshot: AiModelConfigSnapshot,
    val activatedNewConfig: Boolean,
    val errorMessage: String? = null
)

/**
 * AI 雲端模板路由設定提供者介面。
 *
 * 由 Data 層的 `FirebaseAiModelConfigProvider` 實作，讓所有呼叫 Firebase AI Logic Server Prompt Templates
 * 的服務能在每次建立請求時動態讀取最新生效的 Template ID 與逾時設定，並讓設定頁透過 `StateFlow` 即時反映同步狀態。
 */
interface AiModelConfigProvider {
    val configSnapshot: StateFlow<AiModelConfigSnapshot>
    fun currentConfig(): AiModelConfig
    suspend fun refreshNow(): AiModelConfigRefreshResult
}
