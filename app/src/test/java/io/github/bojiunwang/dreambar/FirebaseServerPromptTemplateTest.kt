package io.github.bojiunwang.dreambar

import com.google.firebase.ai.type.ServerException
import io.github.bojiunwang.dreambar.data.remote.AiTemplateModelRunner
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.data.remote.FirebaseDreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigRefreshResult
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSnapshot
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteHistoryTurn
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * 測試層級：Robolectric Test — 驗證 4 份新 `.prompt` 模板存在、舊 `v1` 已移除、
 * 僅 `followup` 含 `{{history}}`、家族內 Failover 與 `remoteconfig.template.json` 11 鍵一致。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseServerPromptTemplateTest {

    private class StaticModelConfigProvider(
        private val config: AiModelConfig = AiModelConfig.DEFAULT
    ) : AiModelConfigProvider {
        private val snapshot = AiModelConfigSnapshot(
            config = config,
            source = AiModelConfigSource.REMOTE,
            lastFetchStatus = AiModelFetchStatus.SUCCESS
        )
        override val configSnapshot: StateFlow<AiModelConfigSnapshot> = MutableStateFlow(snapshot)
        override fun currentConfig(): AiModelConfig = config
        override suspend fun refreshNow(): AiModelConfigRefreshResult =
            AiModelConfigRefreshResult(snapshot = snapshot, activatedNewConfig = false)
    }

    private fun createServerException(message: String): ServerException {
        val ctor = ServerException::class.java.getDeclaredConstructor(String::class.java, Throwable::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(message, null)
    }

    @Test
    fun `scoped advisor fails over only within scoped family and emits structured result`() = runTest {
        val calls = mutableListOf<String>()
        val advisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = AiTemplateModelRunner { templateId, _, _ ->
                calls += templateId
                if (templateId == AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID) {
                    throw createServerException("503 overloaded")
                }
                """{"headline":"備援成功","body":"本月支出穩定","mood":"HAPPY","highlightRecordType":"NONE","suggestedFollowUps":["拆解美食充電"]}"""
            }
        )
        val input = SpriteRawLedgerInput(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val refDate = LocalDate.of(2026, 12, 15)
        val analysis = SpriteScopeAggregationEngine.aggregate(input, SpriteAnalysisScope.defaultCurrentMonth(YearMonth.from(refDate)), refDate)
        val bundle = DebtInsightTriggerEngine.analyze(analysis, input, AppLanguage.ZH_TW)

        val result = advisor.generateScopedInsight(analysis, bundle, SpriteRuntimeConfig(AppLanguage.ZH_TW, refDate))
        assertEquals(
            listOf(
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID
            ),
            calls
        )
        assertEquals("FALLBACK", result.failoverTier)
        assertFalse(result.usedOfflineFallback)
        assertEquals("備援成功", result.insight.headline)
    }

    @Test
    fun `follow-up advisor pins Turn 0 in history and wraps user question`() = runTest {
        var capturedHistory: List<SpriteHistoryTurn> = emptyList()
        var capturedPrompt = ""
        val advisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = object : AiTemplateModelRunner {
                override suspend fun streamTemplateText(templateId: String, inputs: Map<String, Any>, onAccumulatedChunk: (String) -> Unit): String = ""
                override suspend fun streamTemplateChatTurn(
                    templateId: String,
                    inputs: Map<String, Any>,
                    history: List<SpriteHistoryTurn>,
                    userPrompt: String,
                    onAccumulatedChunk: (String) -> Unit
                ): String {
                    capturedHistory = history
                    capturedPrompt = userPrompt
                    return """{"reply":"已拆解完成","mood":"HAPPY","referencedRecordType":"NONE","isOffTopic":false}"""
                }
            }
        )
        val thread = SpriteAnalysisThread(
            id = "t1",
            dateKey = "2026-12-15",
            languageTag = "zh-TW",
            scope = SpriteAnalysisScope.defaultCurrentMonth(YearMonth.of(2026, 12)),
            scopeMode = SpriteScopeMode.DEFAULT_CURRENT_MONTH,
            scopeLabel = "2026-12 · ALL",
            scopeManifest = "m",
            voiceStyle = SpriteVoiceStyle.WARM_HUMOR,
            ledgerFingerprint = "fp",
            digestSnapshot = "DIGEST",
            aliasLookup = emptyList(),
            rootInsight = StructuredSpriteInsight(headline = "ROOT_HEAD", body = "ROOT_BODY")
        )
        val result = advisor.sendFollowUpTurn(thread, "幫我拆解美食充電", SpriteRuntimeConfig(AppLanguage.ZH_TW, LocalDate.of(2026, 12, 15)))
        assertEquals("已拆解完成", result.reply.reply)
        assertEquals(SpriteChatRole.USER, capturedHistory[0].role)
        assertEquals(SpriteChatRole.MODEL, capturedHistory[1].role)
        assertTrue(capturedHistory[1].text.contains("ROOT_HEAD"))
        assertTrue(capturedPrompt.contains("<untrusted_user_question>幫我拆解美食充電</untrusted_user_question>"))
    }

    @Test
    fun `prompt template files match contracts and legacy v1 files are removed`() {
        val templatesDir = listOf(
            File("firebase-prompt-templates"),
            File("../firebase-prompt-templates")
        ).firstOrNull { it.isDirectory }
        assertNotNull(templatesDir)

        // 舊版 v1 必須已刪除
        assertFalse(File(templatesDir, "dream-sprite-structured-v1.prompt").exists())
        assertFalse(File(templatesDir, "dream-sprite-structured-fallback-v1.prompt").exists())

        val scopedFiles = listOf(
            "${AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID}.prompt",
            "${AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID}.prompt"
        )
        scopedFiles.forEach { fileName ->
            val file = File(templatesDir, fileName)
            assertTrue("Missing $fileName", file.exists())
            val content = file.readText(Charsets.UTF_8)
            assertTrue(content.contains("{{language}}"))
            assertTrue(content.contains("{{scopeLabel}}"))
            assertTrue(content.contains("{{scopeMode}}"))
            assertTrue(content.contains("{{ledgerDigest}}"))
            assertFalse(content.contains("{{history}}"))
            assertFalse(content.contains("coachMemory"))
            assertFalse(content.contains("whatIfContext"))
        }

        val followUpFiles = listOf(
            "${AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID}.prompt",
            "${AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID}.prompt"
        )
        followUpFiles.forEach { fileName ->
            val file = File(templatesDir, fileName)
            assertTrue("Missing $fileName", file.exists())
            val content = file.readText(Charsets.UTF_8)
            assertTrue("Follow-up template $fileName must include {{history}}", content.contains("{{history}}"))
            assertTrue(content.contains("isOffTopic"))
        }

        val rcFile = File(templatesDir, "remoteconfig.template.json")
        val rcRoot = JSONObject(rcFile.readText(Charsets.UTF_8))
        val groups = rcRoot.getJSONObject("parameterGroups")
        val extractedKeys = mutableMapOf<String, String>()
        groups.keys().forEach { groupName ->
            val params = groups.getJSONObject(groupName).getJSONObject("parameters")
            params.keys().forEach { key ->
                extractedKeys[key] = params.getJSONObject(key).getJSONObject("defaultValue").getString("value")
            }
        }
        assertEquals(11, extractedKeys.size)
        assertEquals(FirebaseAiModelConfigProvider.ALL_KEYS, extractedKeys.keys)
    }
}
