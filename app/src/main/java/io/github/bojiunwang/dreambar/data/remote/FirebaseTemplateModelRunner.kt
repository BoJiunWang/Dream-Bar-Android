package io.github.bojiunwang.dreambar.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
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
 * 執行 Firebase Server Prompt Template 並以串流回傳累積文字的純介面（DIP 隔離 SDK）。
 */
fun interface AiTemplateModelRunner {
    suspend fun streamTemplateText(
        templateId: String,
        inputs: Map<String, Any>,
        onAccumulatedChunk: (String) -> Unit
    ): String
}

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
}

/**
 * 共用「主模板 → 備援模板」分段逾時容錯執行器。
 */
internal suspend fun executeTemplateWithFailover(
    tag: String,
    runner: AiTemplateModelRunner,
    primaryTemplateId: String,
    fallbackTemplateId: String,
    modelConfig: AiModelConfig,
    inputs: Map<String, Any>,
    onAccumulatedChunk: (String) -> Unit = {}
): String {
    try {
        return withTimeout(modelConfig.primaryTimeoutMs) {
            runner.streamTemplateText(
                templateId = primaryTemplateId,
                inputs = inputs,
                onAccumulatedChunk = onAccumulatedChunk
            )
        }
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        safeLogTemplateWarning(
            tag,
            "Primary template ($primaryTemplateId) timed out after ${modelConfig.primaryTimeoutMs}ms; falling back to $fallbackTemplateId",
            e
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: AiTemplateNotFoundException) {
        throw e
    } catch (e: Exception) {
        if (isTemplateNotFoundError(e)) {
            throw AiTemplateNotFoundException(templateId = primaryTemplateId, cause = e)
        }
        if (!isTransientTemplateAiFailure(e)) {
            throw e
        }
        safeLogTemplateWarning(
            tag,
            "Primary template ($primaryTemplateId) hit transient error; falling back to $fallbackTemplateId",
            e
        )
    }

    return try {
        withTimeout(modelConfig.fallbackTimeoutMs) {
            runner.streamTemplateText(
                templateId = fallbackTemplateId,
                inputs = inputs,
                onAccumulatedChunk = onAccumulatedChunk
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: AiTemplateNotFoundException) {
        throw e
    } catch (e: Exception) {
        if (isTemplateNotFoundError(e)) {
            throw AiTemplateNotFoundException(templateId = fallbackTemplateId, cause = e)
        }
        throw e
    }
}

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
