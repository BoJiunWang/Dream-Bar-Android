package io.github.bojiunwang.dreambar.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteHistoryTurn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/**
 * 檔案層級：Data / Firebase AI Logic Server Prompt Templates 共用執行器與容錯切換層
 * 套用模式：Adapter Pattern + Strategy Pattern（DIP 依賴反轉）+ Split-Timeout Failover
 * 原生 API：Firebase AI Logic (`Firebase.ai.templateGenerativeModel()`) + App Check Attestation
 *
 * 為什麼這樣設計（Why）：
 * 1. 圓夢小精靈與 AI 帳單解析皆改採 Firebase Server Prompt Templates，透過共用 [AiTemplateModelRunner] 介面
 *    隔離 `Firebase.ai.templateGenerativeModel()`（屬於 `@PublicPreviewAPI` 實驗預覽 API），讓單元測試
 *    能以純假實作驗證送出的 `templateId`、`inputs` 與主／備援自動切換邏輯，完全不依賴實機 Firebase 環境。
 * 2. 集中處理「模板不存在（404 / NOT_FOUND）」與「暫時性網路／限流／逾時（429 / 503 / 504 / Timeout）」分類：
 *    - 模板尚未在 Firebase Console 建立時立即拋出 [AiTemplateNotFoundException]，不浪費時間重試備援，
 *      並讓 UI 顯示明確可行動的提示。
 *    - 僅於暫時性錯誤或主模板逾時時自動切換至備援模板，兼顧品質與回應速度。
 */

private val TEMPLATE_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val TEMPLATE_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403|404)\\b")
private val TEMPLATE_NOT_FOUND_HTTP_REGEX = Regex("\\b404\\b")
private val TEMPLATE_TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * 明確標示 Firebase Console 尚未建立或找不到指定 Server Prompt Template ID 的例外。
 */
class AiTemplateNotFoundException(
    val templateId: String,
    cause: Throwable? = null
) : Exception("Firebase Server Prompt Template '$templateId' was not found.", cause)

/**
 * 明確標示 Firebase Remote Config 緊急開關已暫時停用該雲端 AI 功能（例行保養或流量控管中）。
 */
class AiFeaturePausedException(
    val featureName: String
) : Exception("Firebase Remote Config has temporarily paused cloud AI for '$featureName'.")

/**
 * 執行 Firebase Server Prompt Template 並以串流回傳累積文字的純介面（DIP 隔離 SDK）。
 * 維持 `fun interface` 以相容既有單抽象方法 lambda 測試假實作。
 */
fun interface AiTemplateModelRunner {
    suspend fun streamTemplateText(
        templateId: String,
        inputs: Map<String, Any>,
        onAccumulatedChunk: (String) -> Unit
    ): String

    /** 執行多輪追問串流（`startChat`），預設拋出未實作例外供既有單輪 lambda 測試相容。 */
    suspend fun streamTemplateChatTurn(
        templateId: String,
        inputs: Map<String, Any>,
        history: List<SpriteHistoryTurn>,
        userPrompt: String,
        onAccumulatedChunk: (String) -> Unit
    ): String {
        throw UnsupportedOperationException("streamTemplateChatTurn is not implemented by this runner.")
    }
}

/**
 * 容錯執行器回傳結果（含最終文字、實際命中模板 ID 與容錯層級供非 PII 遙測記錄）。
 */
internal data class TemplateExecutionResult(
    val text: String,
    val templateId: String,
    val failoverTier: String
)

/**
 * 正式環境實作：透過 `Firebase.ai.templateGenerativeModel()` 呼叫雲端 Server Prompt Template。
 *
 * 新手重點：Firebase AI Logic 的 Server Prompt Templates API 在目前 SDK 版本（18.3.0）標註為
 * `@OptIn(PublicPreviewAPI::class)`，集中封裝在此類別即可避免預覽標註散落全專案。
 */
@OptIn(PublicPreviewAPI::class)
class FirebaseAiTemplateModelRunner : AiTemplateModelRunner {

    // 延遲存取 Firebase.ai.templateGenerativeModel()，避免類別建構期過早觸發 Firebase 初始化
    private val templateModel by lazy { Firebase.ai.templateGenerativeModel() }

    override suspend fun streamTemplateText(
        templateId: String,
        inputs: Map<String, Any>,
        onAccumulatedChunk: (String) -> Unit
    ): String {
        val accumulated = StringBuilder()
        templateModel.generateContentStream(
            templateId = templateId,
            inputs = inputs
        ).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onAccumulatedChunk(accumulated.toString())
            }
        }
        return accumulated.toString()
    }

    override suspend fun streamTemplateChatTurn(
        templateId: String,
        inputs: Map<String, Any>,
        history: List<SpriteHistoryTurn>,
        userPrompt: String,
        onAccumulatedChunk: (String) -> Unit
    ): String {
        val historyContents = history.map { turn ->
            Content(
                role = if (turn.role == SpriteChatRole.USER) "user" else "model",
                parts = listOf(TextPart(turn.text))
            )
        }
        val accumulated = StringBuilder()
        templateModel.startChat(
            templateId = templateId,
            inputs = inputs,
            history = historyContents
        ).sendMessageStream(userPrompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onAccumulatedChunk(accumulated.toString())
            }
        }
        return accumulated.toString()
    }
}

/**
 * 建立去重且保序的候選模板鏈：`[遠端主模板, 遠端備援模板, 內建 v1 主模板, 內建 v1 備援模板]`。
 *
 * 為什麼這樣設計（Why）：
 * 當營運透過 Remote Config 誤切到尚未建立或拼錯字的新版 Template ID（如 `v2`）導致 404 時，
 * 系統會先嘗試遠端備援，再自動無縫降級回內建已驗證的 `v1` 主／備援模板，避免影響線上使用者；
 * 同時透過 `linkedSetOf` 去重，確保預設情境下不會重複呼叫相同的 `v1` 模板。
 */
internal fun buildCandidateTemplateIds(
    primaryTemplateId: String,
    fallbackTemplateId: String,
    defaultPrimaryTemplateId: String = primaryTemplateId,
    defaultFallbackTemplateId: String = fallbackTemplateId
): List<String> = linkedSetOf(
    primaryTemplateId.trim(),
    fallbackTemplateId.trim(),
    defaultPrimaryTemplateId.trim(),
    defaultFallbackTemplateId.trim()
).filter { it.isNotEmpty() }

/**
 * 共用「多階安全降級（遠端主 → 遠端備援 → 內建 v1 主 → 內建 v1 備援）」分段逾時容錯執行器。
 *
 * 容錯策略：
 * - 遇到逾時（`TimeoutCancellationException`）、暫時性錯誤（429 / 503 / 504 / QuotaExceeded）
 *   或模板不存在（`404 / NOT_FOUND`）時，記錄警訊並自動降級至下一個候選模板，確保使用者不中斷。
 * - 遇到不可恢復錯誤（`CancellationException`、400 / 401 / 403 / App Check 驗證失敗）立即快速失敗，不浪費重試。
 * - 若所有候選模板皆因 404 失敗，才統一拋出 [AiTemplateNotFoundException] 供 UI 引導排查。
 */
internal suspend fun executeTemplateWithFailoverResult(
    tag: String,
    primaryTemplateId: String,
    fallbackTemplateId: String,
    modelConfig: AiModelConfig,
    defaultPrimaryTemplateId: String = primaryTemplateId,
    defaultFallbackTemplateId: String = fallbackTemplateId,
    invokeCandidate: suspend (String) -> String
): TemplateExecutionResult {
    val candidates = buildCandidateTemplateIds(
        primaryTemplateId = primaryTemplateId,
        fallbackTemplateId = fallbackTemplateId,
        defaultPrimaryTemplateId = defaultPrimaryTemplateId,
        defaultFallbackTemplateId = defaultFallbackTemplateId
    )
    require(candidates.isNotEmpty()) { "At least one candidate template ID is required." }

    var lastError: Throwable? = null
    var sawNotFound = false

    for ((index, candidateId) in candidates.withIndex()) {
        val timeoutMs = if (index == 0) modelConfig.primaryTimeoutMs else modelConfig.fallbackTimeoutMs
        val nextCandidateId = candidates.getOrNull(index + 1)
        val tier = when (index) {
            0 -> "PRIMARY"
            1 -> "FALLBACK"
            2 -> "DEFAULT_PRIMARY"
            else -> "DEFAULT_FALLBACK"
        }

        try {
            val text = withTimeout(timeoutMs) {
                invokeCandidate(candidateId)
            }
            return TemplateExecutionResult(
                text = text,
                templateId = candidateId,
                failoverTier = tier
            )
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            lastError = e
            if (nextCandidateId != null) {
                safeLogTemplateWarning(
                    tag,
                    "Template ($candidateId) timed out after ${timeoutMs}ms; falling back to $nextCandidateId",
                    e
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiTemplateNotFoundException) {
            sawNotFound = true
            lastError = e
            if (nextCandidateId != null) {
                safeLogTemplateWarning(
                    tag,
                    "Template ($candidateId) returned 404 NOT_FOUND; auto-downgrading to $nextCandidateId",
                    e
                )
            }
        } catch (e: Exception) {
            if (isTemplateNotFoundError(e)) {
                sawNotFound = true
                lastError = AiTemplateNotFoundException(templateId = primaryTemplateId, cause = e)
                if (nextCandidateId != null) {
                    safeLogTemplateWarning(
                        tag,
                        "Template ($candidateId) returned 404 NOT_FOUND; auto-downgrading to $nextCandidateId",
                        e
                    )
                }
                continue
            }
            if (!isTransientTemplateAiFailure(e)) {
                // 非暫時性錯誤（如 400 / 401 / 403 / App Check 失敗）直接拋出，避免無意義降級重試
                throw e
            }
            lastError = e
            if (nextCandidateId != null) {
                safeLogTemplateWarning(
                    tag,
                    "Template ($candidateId) hit transient error; falling back to $nextCandidateId",
                    e
                )
            }
        }
    }

    if (sawNotFound && (lastError is AiTemplateNotFoundException || (lastError != null && isTemplateNotFoundError(lastError)))) {
        throw AiTemplateNotFoundException(templateId = primaryTemplateId, cause = lastError)
    }
    throw lastError ?: IllegalStateException("Template execution exhausted all candidates without a result.")
}

internal suspend fun executeTemplateWithFailover(
    tag: String,
    runner: AiTemplateModelRunner,
    primaryTemplateId: String,
    fallbackTemplateId: String,
    modelConfig: AiModelConfig,
    inputs: Map<String, Any>,
    defaultPrimaryTemplateId: String = primaryTemplateId,
    defaultFallbackTemplateId: String = fallbackTemplateId,
    onAccumulatedChunk: (String) -> Unit = {}
): String = executeTemplateWithFailoverResult(
    tag = tag,
    primaryTemplateId = primaryTemplateId,
    fallbackTemplateId = fallbackTemplateId,
    modelConfig = modelConfig,
    defaultPrimaryTemplateId = defaultPrimaryTemplateId,
    defaultFallbackTemplateId = defaultFallbackTemplateId
) { candidateId ->
    runner.streamTemplateText(
        templateId = candidateId,
        inputs = inputs,
        onAccumulatedChunk = onAccumulatedChunk
    )
}.text

internal fun isTemplateNotFoundError(e: Throwable): Boolean {
    if (e is AiTemplateNotFoundException) return true
    val message = buildErrorChainMessage(e)
    return TEMPLATE_NOT_FOUND_HTTP_REGEX.containsMatchIn(message) ||
        "not_found" in message ||
        ("template" in message && ("not found" in message || "does not exist" in message || "missing" in message))
}

internal fun isTransientTemplateAiFailure(e: Exception): Boolean {
    if (isTemplateNotFoundError(e)) return false
    if (e is RequestTimeoutException || e is QuotaExceededException) {
        return true
    }
    if (e is ServerException) {
        val message = buildErrorChainMessage(e)
        if ("app check" in message ||
            "appcheck" in message ||
            "recaptcha" in message ||
            TEMPLATE_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)
        ) {
            return false
        }
        return TEMPLATE_TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
            TEMPLATE_TRANSIENT_PHRASES.any { phrase -> phrase in message }
    }
    return false
}

private fun buildErrorChainMessage(e: Throwable): String {
    val sb = StringBuilder()
    var cursor: Throwable? = e
    var depth = 0
    while (cursor != null && depth < 4) {
        cursor.message?.let { sb.append(it).append(' ') }
        cursor = cursor.cause
        depth++
    }
    return sb.toString().lowercase()
}

private fun safeLogTemplateWarning(tag: String, message: String, error: Throwable) {
    try {
        Log.w(tag, message, error)
    } catch (_: Throwable) {
    }
}
