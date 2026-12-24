package io.github.bojiunwang.dreambar.data.remote

import android.util.Log
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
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
 * 套用模式：Adapter Pattern + Automatic Failover Strategy + Dependency Inversion
 * 原生 API：Firebase AI Logic (`Firebase.ai.templateGenerativeModel()`) + Firebase Remote Config + App Check
 *
 * 為什麼這樣設計（Why）：
 * 1. 所有系統提示詞、六種人設規則、聖經經文指引與 JSON Output Schema 均已搬上 Firebase Console
 *    Server Prompt Templates（預設主模板 `dream-sprite-structured-v1`、備援模板 `dream-sprite-structured-fallback-v1`），
 *    客戶端僅送出精簡的結構化 `inputs` Map，不再將 Prompt 或 Schema 硬編碼進 APK。
 * 2. 主／備援 Template ID 與分段逾時皆由 [AiModelConfigProvider]（Firebase Remote Config）動態提供；
 *    遇到暫時性逾時／429／503 時自動切換至備援模板，遇到 404（雲端模板尚未建立）則即時拋出
 *    [AiTemplateNotFoundException] 讓 UI 清楚提示。
 */
private const val TAG = "DreamSpriteAdvisor"

class FirebaseDreamSpriteAdvisor(
    private val modelConfigProvider: AiModelConfigProvider = FirebaseAiModelConfigProvider.shared,
    private val templateRunner: AiTemplateModelRunner = FirebaseAiTemplateModelRunner()
) : DreamSpriteAdvisor {

    override suspend fun streamInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        previousSpeech: String?,
        onChunk: (String) -> Unit
    ): String {
        val analysisBundle = DebtInsightTriggerEngine.analyze(snapshot)
        val insight = generateStructuredInsight(
            snapshot = snapshot,
            lens = lens,
            analysisBundle = analysisBundle,
            previousSpeech = previousSpeech,
            whatIfScenario = null,
            onStatusChunk = onChunk
        )
        return insight.body
    }

    override suspend fun generateStructuredInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String?,
        whatIfScenario: WhatIfScenario?,
        onStatusChunk: (String) -> Unit
    ): StructuredSpriteInsight {
        val inputs = SpriteLedgerContextBuilder.buildStructuredTemplateInputs(
            snapshot = snapshot,
            lens = lens,
            analysisBundle = analysisBundle,
            previousSpeech = previousSpeech,
            whatIfScenario = whatIfScenario
        )

        // 每次請求即時讀取最新生效的 Remote Config 模板路由設定，確保雲端調整 Template ID 後立即生效
        val modelConfig = modelConfigProvider.currentConfig()
        val rawJson = executeTemplateWithFailover(
            tag = TAG,
            runner = templateRunner,
            primaryTemplateId = modelConfig.spritePrimaryTemplateId,
            fallbackTemplateId = modelConfig.spriteFallbackTemplateId,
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
