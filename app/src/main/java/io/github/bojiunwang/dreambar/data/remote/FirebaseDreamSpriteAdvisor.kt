package io.github.bojiunwang.dreambar.data.remote

import android.util.Log
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario

/**
 * 檔案層級：Data / Firebase AI Logic Server Prompt Templates 圓夢小精靈實作層
 * 套用模式：Adapter Pattern + Multi-Tier Automatic Failover Strategy + Dependency Inversion
 * 原生 API：Firebase AI Logic (`Firebase.ai.templateGenerativeModel()`) + Firebase Remote Config + App Check
 *
 * 為什麼這樣設計（Why）：
 * 1. 所有系統提示詞、六種人設規則、聖經經文指引與 JSON Output Schema 均已搬上 Firebase Console
 *    Server Prompt Templates（預設主模板 `dream-sprite-structured-v1`、備援模板 `dream-sprite-structured-fallback-v1`），
 *    客戶端僅送出精簡的結構化 `inputs` Map，不再將 Prompt 或 Schema 硬編碼進 APK。
 * 2. 主／備援 Template ID、分段逾時與緊急開關皆由 [AiModelConfigProvider]（Firebase Remote Config）動態提供；
 *    若遠端關閉小精靈 AI 開關即立刻阻斷呼叫，若遠端新版本模板 404 或逾時／429／503，則依序自動降級至
 *    遠端備援與內建 `v1` 穩定模板，確保使用者體驗不中斷。
 */
private const val TAG = "DreamSpriteAdvisor"

class FirebaseDreamSpriteAdvisor(
    private val modelConfigProvider: AiModelConfigProvider = FirebaseAiModelConfigProvider.shared,
    private val templateRunner: AiTemplateModelRunner = FirebaseAiTemplateModelRunner()
) : DreamSpriteAdvisor {

    override suspend fun generateStructuredInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String?,
        whatIfScenario: WhatIfScenario?,
        onStatusChunk: (String) -> Unit
    ): StructuredSpriteInsight {
        // 每次請求即時讀取最新生效的 Remote Config 模板路由與緊急開關
        val modelConfig = modelConfigProvider.currentConfig()
        if (!modelConfig.spriteAiEnabled) {
            throw AiFeaturePausedException("sprite")
        }

        val inputs = SpriteLedgerContextBuilder.buildStructuredTemplateInputs(
            snapshot = snapshot,
            lens = lens,
            analysisBundle = analysisBundle,
            previousSpeech = previousSpeech,
            whatIfScenario = whatIfScenario
        )

        val rawJson = executeTemplateWithFailover(
            tag = TAG,
            runner = templateRunner,
            primaryTemplateId = modelConfig.spritePrimaryTemplateId,
            fallbackTemplateId = modelConfig.spriteFallbackTemplateId,
            defaultPrimaryTemplateId = AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID,
            defaultFallbackTemplateId = AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID,
            modelConfig = modelConfig,
            inputs = inputs,
            onAccumulatedChunk = onStatusChunk
        )

        val parsed = StructuredSpriteInsight.fromJsonString(rawJson, analysisBundle)
        if (parsed != null) {
            return ensureFallbackGapPromptIfNeeded(parsed, snapshot, analysisBundle)
        }
        try {
            Log.w(TAG, "Failed to parse structured JSON insight from template; degrading to local deterministic insight.")
        } catch (_: Throwable) {
        }
        return DebtInsightTriggerEngine.buildOfflineFallbackInsight(snapshot, analysisBundle)
    }

    private fun ensureFallbackGapPromptIfNeeded(
        insight: StructuredSpriteInsight,
        snapshot: SpriteLedgerSnapshot,
        analysisBundle: DebtAnalysisBundle
    ): StructuredSpriteInsight {
        if (insight.gapFillPrompt != null) return insight
        val gapTrigger = analysisBundle.triggers.firstOrNull {
            it.type == DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN ||
                it.type == DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR
        } ?: return insight
        val localGap = DebtInsightTriggerEngine.buildLocalGapPrompt(
            trigger = gapTrigger,
            isEn = snapshot.language == AppLanguage.EN
        ) ?: return insight
        return insight.copy(gapFillPrompt = localGap)
    }
}
