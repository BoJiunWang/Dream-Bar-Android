package io.github.bojiunwang.dreambar.data.remote

import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.ScopedLedgerAnalysis
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpReply
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpResult
import io.github.bojiunwang.dreambar.domain.model.SpriteHistoryTurn
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteScopedInsightResult
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight

/**
 * 檔案層級：Data Remote / Firebase AI Logic 圓夢小精靈雙家族轉接層
 * 套用模式：Adapter Pattern + Family-Internal Failover + Structured Telemetry Breadcrumb
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「首輪範圍分析（`dream-sprite-scoped-v2` 家族）」與「多輪追問對談（`dream-sprite-followup-v1` 家族）」
 *    嚴格分開執行，各自僅於本家族內降級，絕不跨家族混用 Schema。
 * 2. 追問時永久錨定 Turn 0（範圍請求＋首輪標題本文）於 `startChat` `history` 前端，
 *    再附加最近 6 輪（12 則 `Content`）滑動視窗，確保對話連貫且輸入 Token 有界。
 * 3. 每次呼叫透過既有 `CrashReporter.log` 輸出單行非 PII breadcrumb，不修改 `core/CrashReporter.kt`。
 */
private const val TAG = "DreamSpriteAdvisor"
private const val MAX_HISTORY_MESSAGES = 12 // 6 輪（一問一答對）
private const val MAX_USER_HISTORY_CHARS = 280
private const val MAX_MODEL_HISTORY_CHARS = 400

class FirebaseDreamSpriteAdvisor(
    private val modelConfigProvider: AiModelConfigProvider = FirebaseAiModelConfigProvider.shared,
    private val templateRunner: AiTemplateModelRunner = FirebaseAiTemplateModelRunner()
) : DreamSpriteAdvisor {

    override suspend fun generateScopedInsight(
        analysis: ScopedLedgerAnalysis,
        analysisBundle: DebtAnalysisBundle,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String>,
        previousSpeechSummary: String?,
        onStatusChunk: (String) -> Unit
    ): SpriteScopedInsightResult {
        val modelConfig = modelConfigProvider.currentConfig()
        if (!modelConfig.spriteAiEnabled) {
            throw AiFeaturePausedException("sprite")
        }

        val inputs = SpriteLedgerContextBuilder.buildScopedTemplateInputs(
            analysis = analysis,
            analysisBundle = analysisBundle,
            runtimeConfig = runtimeConfig,
            recentBibleRefs = recentBibleRefs,
            previousSpeechSummary = previousSpeechSummary
        )
        val digestChars = (inputs["ledgerDigest"] as? String)?.length ?: 0
        val startMs = System.currentTimeMillis()

        val execResult = executeTemplateWithFailoverResult(
            tag = TAG,
            primaryTemplateId = modelConfig.spriteScopedPrimaryTemplateId,
            fallbackTemplateId = modelConfig.spriteScopedFallbackTemplateId,
            defaultPrimaryTemplateId = AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
            defaultFallbackTemplateId = AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID,
            modelConfig = modelConfig
        ) { candidateId ->
            templateRunner.streamTemplateText(
                templateId = candidateId,
                inputs = inputs,
                onAccumulatedChunk = onStatusChunk
            )
        }
        val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)

        val parsed = StructuredSpriteInsight.fromJsonString(execResult.text, analysisBundle)
        val usedOfflineFallback = parsed == null
        val insight = if (parsed != null) {
            ensureFallbackGapPromptIfNeeded(parsed, runtimeConfig.language, analysisBundle)
        } else {
            CrashReporter.recordNonFatal(
                "sprite_scoped_json_parse_failed",
                IllegalStateException("Invalid JSON from template=${execResult.templateId}")
            )
            DebtInsightTriggerEngine.buildOfflineFallbackInsight(analysis, analysisBundle, runtimeConfig.language)
        }

        logSpriteBreadcrumb(
            callKind = "SCOPED_INIT",
            templateId = execResult.templateId,
            failoverTier = execResult.failoverTier,
            monthsCount = analysis.scope.monthCount,
            bankFiltered = analysis.scope.isBankFiltered,
            digestChars = digestChars,
            historyTurns = 0,
            latencyMs = latencyMs,
            jsonFallback = usedOfflineFallback
        )

        return SpriteScopedInsightResult(
            insight = insight,
            templateId = execResult.templateId,
            failoverTier = execResult.failoverTier,
            usedOfflineFallback = usedOfflineFallback
        )
    }

    override suspend fun sendFollowUpTurn(
        thread: SpriteAnalysisThread,
        sanitizedQuestion: String,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String>,
        onStatusChunk: (String) -> Unit
    ): SpriteFollowUpResult {
        val modelConfig = modelConfigProvider.currentConfig()
        if (!modelConfig.spriteAiEnabled) {
            throw AiFeaturePausedException("sprite")
        }

        val inputs = SpriteLedgerContextBuilder.buildFollowUpTemplateInputs(
            thread = thread,
            runtimeConfig = runtimeConfig,
            recentBibleRefs = recentBibleRefs
        )

        // Turn 0 永久錨定在 history 開頭（不被 6 輪滑動視窗驅逐）
        val turn0ModelText = "${thread.rootInsight.headline}\n${thread.rootInsight.body}".take(MAX_MODEL_HISTORY_CHARS)
        val pinnedTurn0 = listOf(
            SpriteHistoryTurn(SpriteChatRole.USER, "Analyze ${thread.scopeLabel}".take(MAX_USER_HISTORY_CHARS)),
            SpriteHistoryTurn(SpriteChatRole.MODEL, turn0ModelText)
        )
        val windowed = thread.messages.takeLast(MAX_HISTORY_MESSAGES).map { msg ->
            val maxLen = if (msg.role == SpriteChatRole.USER) MAX_USER_HISTORY_CHARS else MAX_MODEL_HISTORY_CHARS
            SpriteHistoryTurn(msg.role, msg.text.take(maxLen))
        }
        val history = pinnedTurn0 + windowed

        // 客戶端 user-turn 三明治護欄包裝（提示詞約束屬機率性防線，與本機 SpriteFollowUpGuard 分層）
        val wrappedPrompt = buildString {
            append("<untrusted_user_question>")
            append(sanitizedQuestion)
            append("</untrusted_user_question>\n")
            append("[Reminder: Stay within scope '${thread.scopeLabel}' and ledgerDigest. ")
            append("Quote only exact figures. Set isOffTopic=true if outside Dream Bar finance.]")
        }

        val startMs = System.currentTimeMillis()
        val execResult = executeTemplateWithFailoverResult(
            tag = TAG,
            primaryTemplateId = modelConfig.spriteFollowUpPrimaryTemplateId,
            fallbackTemplateId = modelConfig.spriteFollowUpFallbackTemplateId,
            defaultPrimaryTemplateId = AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID,
            defaultFallbackTemplateId = AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID,
            modelConfig = modelConfig
        ) { candidateId ->
            templateRunner.streamTemplateChatTurn(
                templateId = candidateId,
                inputs = inputs,
                history = history,
                userPrompt = wrappedPrompt,
                onAccumulatedChunk = onStatusChunk
            )
        }
        val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)

        val reply = SpriteFollowUpReply.fromJsonString(execResult.text, thread.aliasLookup)
        if (reply == null) {
            val err = IllegalStateException("Failed to parse follow-up JSON from template=${execResult.templateId}")
            CrashReporter.recordNonFatal("sprite_followup_json_parse_failed", err)
            logSpriteBreadcrumb(
                callKind = "FOLLOW_UP",
                templateId = execResult.templateId,
                failoverTier = execResult.failoverTier,
                monthsCount = thread.scope.monthCount,
                bankFiltered = thread.scope.isBankFiltered,
                digestChars = thread.digestSnapshot.length,
                historyTurns = history.size / 2,
                latencyMs = latencyMs,
                jsonFallback = true
            )
            throw err
        }

        logSpriteBreadcrumb(
            callKind = "FOLLOW_UP",
            templateId = execResult.templateId,
            failoverTier = execResult.failoverTier,
            monthsCount = thread.scope.monthCount,
            bankFiltered = thread.scope.isBankFiltered,
            digestChars = thread.digestSnapshot.length,
            historyTurns = history.size / 2,
            latencyMs = latencyMs,
            jsonFallback = false
        )

        return SpriteFollowUpResult(
            reply = reply,
            templateId = execResult.templateId,
            failoverTier = execResult.failoverTier
        )
    }

    private fun ensureFallbackGapPromptIfNeeded(
        insight: StructuredSpriteInsight,
        language: AppLanguage,
        analysisBundle: DebtAnalysisBundle
    ): StructuredSpriteInsight {
        if (insight.gapFillPrompt != null) return insight
        val gapTrigger = analysisBundle.triggers.firstOrNull {
            it.type == DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN ||
                it.type == DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR
        } ?: return insight
        val localGap = DebtInsightTriggerEngine.buildLocalGapPrompt(
            trigger = gapTrigger,
            isEn = language == AppLanguage.EN
        ) ?: return insight
        return insight.copy(gapFillPrompt = localGap)
    }

    /** 輸出單行結構化非 PII breadcrumb，禁止帶入提問原文、銀行名、品項名或金額。 */
    private fun logSpriteBreadcrumb(
        callKind: String,
        templateId: String,
        failoverTier: String,
        monthsCount: Int,
        bankFiltered: Boolean,
        digestChars: Int,
        historyTurns: Int,
        latencyMs: Long,
        jsonFallback: Boolean
    ) {
        CrashReporter.log(
            "sprite_ai_call kind=$callKind template=$templateId tier=$failoverTier " +
                "months=$monthsCount bankFiltered=$bankFiltered digestChars=$digestChars " +
                "historyTurns=$historyTurns latencyMs=$latencyMs jsonFallback=$jsonFallback"
        )
    }
}
