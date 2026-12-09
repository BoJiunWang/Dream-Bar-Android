package io.github.bojiunwang.dreambar.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/**
 * 檔案層級：Data / Firebase AI Logic（Gemini）結構化互動分析與串流實作層
 * 套用模式：Adapter Pattern + Automatic Failover Strategy
 * 原生 API：Firebase AI Logic (`Firebase.ai`) + Structured Output (`Schema.obj`) + App Check Attestation
 *
 * 為什麼這樣設計（Why）：
 * 1. `generateStructuredInsight` 使用 Firebase AI Logic 的 `responseMimeType = "application/json"` 與 `responseSchema`，
 *    讓 Gemini 穩定回傳可直接驅動 Compose 互動卡片（高亮項目、追問 Chips、二選一微決策、缺口補齊）的 JSON 結構。
 * 2. 預設採用 `gemini-4-hydrogen`（ThinkingLevel.LOW，25 秒逾時），遇到逾時／429／503 暫時性失敗時
 *    自動切換至 `gemini-3.5-flash-lite`（ThinkingLevel.MINIMAL，35 秒逾時）。
 */
private const val TAG = "DreamSpriteAdvisor"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val STRUCTURED_MAX_OUTPUT_TOKENS = 4096

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

class FirebaseDreamSpriteAdvisor : DreamSpriteAdvisor {

    // 延遲存取 Firebase.ai，避免於類別建構期間過早觸發 Firebase 初始化
    private val aiBackend by lazy { Firebase.ai }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = aiBackend.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemPrompt)
        }
    )

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = aiBackend.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = buildStructuredInsightSchema()
            maxOutputTokens = STRUCTURED_MAX_OUTPUT_TOKENS
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemPrompt)
        }
    )

    private fun buildStructuredInsightSchema(): Schema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string("Short punchy financial insight headline (10-20 CJK chars or 4-10 English words)."),
            "body" to Schema.string("Warm or persona-styled financial insight body strictly grounded in the provided numbers."),
            "mood" to Schema.enumeration(
                values = listOf("HAPPY", "GENTLE_CARE", "IDLE"),
                description = "Visual mood expression for the Dream Sprite mascot."
            ),
            "highlightRecordType" to Schema.enumeration(
                values = listOf("NONE", "INSTALLMENT", "MORTGAGE", "BANK"),
                description = "Type of record highlighted by this insight."
            ),
            "highlightRecordId" to Schema.string("Short alias from the [Record Alias Allowlist] such as I1 or M1."),
            "highlightCtaLabel" to Schema.string("Short label for jumping to the highlighted record."),
            "followUpChips" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "chipId" to Schema.string("Unique short key for this chip."),
                        "label" to Schema.string("Concise button label (6-14 CJK chars or 2-5 English words)."),
                        "actionType" to Schema.enumeration(
                            values = listOf(
                                "PREVIEW_PAYOFF_CASHFLOW",
                                "OPEN_WHAT_IF_PREPAY",
                                "OPEN_WHAT_IF_NEW_ITEM",
                                "FOCUS_RECORD",
                                "ASK_NEXT_ANGLE"
                            )
                        ),
                        "targetRecordId" to Schema.string("Optional alias from the allowlist (e.g. I1, M1)."),
                        "targetRecordType" to Schema.enumeration(
                            values = listOf("NONE", "INSTALLMENT", "MORTGAGE", "BANK")
                        )
                    ),
                    optionalProperties = listOf("targetRecordId", "targetRecordType")
                ),
                description = "2 to 3 contextual follow-up interactive action chips."
            ),
            "microDecision" to Schema.obj(
                properties = mapOf(
                    "questionKey" to Schema.string("Unique snake_case key identifying this AI-crafted micro decision (avoid previously answered keys)."),
                    "prompt" to Schema.string("One-sentence context-specific 2-choice question crafted dynamically from the user's real ledger."),
                    "optionAKey" to Schema.string("Semantic preference key such as emergency_fund, prepay_mortgage, clear_installment, treat_self, shorten_term, reduce_payment."),
                    "optionALabel" to Schema.string("Crisp single-line label for choice A (4-12 CJK chars or 2-5 short English words, balanced length with optionBLabel)."),
                    "optionAFeedback" to Schema.string("Immediate tailored 1-2 sentence feedback in the chosen persona if user selects A."),
                    "optionBKey" to Schema.string("Semantic preference key for choice B."),
                    "optionBLabel" to Schema.string("Crisp single-line label for choice B (4-12 CJK chars or 2-5 short English words, balanced length with optionALabel)."),
                    "optionBFeedback" to Schema.string("Immediate tailored 1-2 sentence feedback in the chosen persona if user selects B.")
                ),
                description = "Dynamically AI-generated 2-choice micro decision. Omit completely if the prompt says today's micro-decision is already answered."
            ),
            "gapFillPrompt" to Schema.obj(
                properties = mapOf(
                    "gapType" to Schema.enumeration(
                        values = listOf("MORTGAGE_LOCK_IN", "INSTALLMENT_ZERO_APR")
                    ),
                    "targetRecordId" to Schema.string("Alias from the allowlist matching the DATA_GAP trigger."),
                    "question" to Schema.string("Short friendly one-tap question to fill the missing data attribute."),
                    "quickChoices" to Schema.array(
                        items = Schema.string("Short choice label.")
                    )
                ),
                optionalProperties = listOf("quickChoices")
            )
        ),
        optionalProperties = listOf(
            "highlightRecordId",
            "highlightCtaLabel",
            "microDecision",
            "gapFillPrompt"
        )
    )

    override suspend fun streamInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        previousSpeech: String?,
        onChunk: (String) -> Unit
    ): String {
        val systemPrompt = SpriteLedgerContextBuilder.buildSystemInstruction(snapshot)
        val userPrompt = SpriteLedgerContextBuilder.buildInsightPrompt(
            lens = lens,
            language = snapshot.language,
            previousSpeech = previousSpeech,
            promptConfig = snapshot.promptConfig
        )

        val primaryModel = createModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            systemPrompt = systemPrompt
        )
        val fallbackModel = createModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt
        )

        return runWithFallback(primary = primaryModel, fallback = fallbackModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    override suspend fun generateStructuredInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String?,
        whatIfScenario: WhatIfScenario?,
        onStatusChunk: (String) -> Unit
    ): StructuredSpriteInsight {
        val systemPrompt = SpriteLedgerContextBuilder.buildStructuredSystemInstruction(
            snapshot = snapshot,
            analysisBundle = analysisBundle
        )
        val userPrompt = SpriteLedgerContextBuilder.buildStructuredUserPrompt(
            lens = lens,
            language = snapshot.language,
            analysisBundle = analysisBundle,
            previousSpeech = previousSpeech,
            whatIfScenario = whatIfScenario,
            promptConfig = snapshot.promptConfig,
            microDecisionAnsweredToday = snapshot.microDecisionAnsweredToday,
            recentAnsweredDecisionKeys = snapshot.recentAnsweredDecisionKeys
        )

        val primaryModel = createStructuredModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            systemPrompt = systemPrompt
        )
        val fallbackModel = createStructuredModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt
        )

        val rawJson = runWithFallback(primary = primaryModel, fallback = fallbackModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStatusChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        val parsed = StructuredSpriteInsight.fromJsonString(rawJson, analysisBundle)
        if (parsed != null) {
            return ensureFallbackGapPromptIfNeeded(parsed, snapshot, analysisBundle)
        }
        Log.w(TAG, "Failed to parse structured JSON insight; degrading to local deterministic insight.")
        return DebtInsightTriggerEngine.buildOfflineFallbackInsight(snapshot, analysisBundle)
    }

    private fun ensureFallbackGapPromptIfNeeded(
        insight: StructuredSpriteInsight,
        snapshot: SpriteLedgerSnapshot,
        analysisBundle: DebtAnalysisBundle
    ): StructuredSpriteInsight {
        if (insight.gapFillPrompt != null) return insight
        val gapTrigger = analysisBundle.triggers.firstOrNull {
            it.type == io.github.bojiunwang.dreambar.domain.model.DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN ||
                it.type == io.github.bojiunwang.dreambar.domain.model.DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR
        } ?: return insight
        val localGap = DebtInsightTriggerEngine.buildLocalGapPrompt(
            trigger = gapTrigger,
            isEn = snapshot.language == io.github.bojiunwang.dreambar.domain.model.AppLanguage.EN
        ) ?: return insight
        return insight.copy(gapFillPrompt = localGap)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message ||
                "appcheck" in message ||
                "recaptcha" in message ||
                NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)
            ) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            try {
                Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
            } catch (_: Throwable) {
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            try {
                Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) hit transient error; falling back", e)
            } catch (_: Throwable) {
            }
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
