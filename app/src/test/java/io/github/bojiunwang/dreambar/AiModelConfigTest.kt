package io.github.bojiunwang.dreambar

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 檔案層級：Test / Firebase Server Prompt Template 路由設定與 Remote Config 預設值驗證測試
 * 套用模式：純單元測試（涵蓋預設值、Template ID 格式防呆、逾時夾限、未初始化降級與 XML 一致性）
 * 原生 API：JUnit 4、`javax.xml.parsers.DocumentBuilderFactory`
 *
 * 為什麼這樣設計（Why）：
 * Remote Config 動態控制圓夢小精靈與 AI 帳單解析的主／備援 Server Prompt Template ID 與分段逾時；
 * 若 XML 預設鍵名與程式常數拼錯，或遠端誤填非法 Template ID／逾時值，會導致全體使用者 AI 功能異常。
 * 此測試在每次建置時自動化把關契約一致性與邊界防護。
 */
class AiModelConfigTest {

    @Test
    fun `default config routes sprite and statement features to v1 Server Prompt Templates`() {
        val defaultConfig = AiModelConfig.DEFAULT
        assertEquals("dream-sprite-structured-v1", defaultConfig.spritePrimaryTemplateId)
        assertEquals("dream-sprite-structured-fallback-v1", defaultConfig.spriteFallbackTemplateId)
        assertEquals("statement-parser-v1", defaultConfig.statementPrimaryTemplateId)
        assertEquals("statement-parser-fallback-v1", defaultConfig.statementFallbackTemplateId)
        assertEquals(25_000L, defaultConfig.primaryTimeoutMs)
        assertEquals(35_000L, defaultConfig.fallbackTimeoutMs)
        assertEquals(10, defaultConfig.spriteMaxDailyWhispers)
        assertEquals(true, defaultConfig.spriteAiEnabled)
        assertEquals(true, defaultConfig.statementParserAiEnabled)
    }

    @Test
    fun `resolve applies valid template ID overrides and safely clamps or falls back invalid values`() {
        val valid = AiModelConfig.resolve(
            spritePrimaryTemplateId = "  dream-sprite-structured-v2  ",
            spriteFallbackTemplateId = "dream_sprite_backup_v2",
            statementPrimaryTemplateId = "statement-parser-v2",
            statementFallbackTemplateId = "statement_parser_fast_v2",
            primaryTimeoutMs = 40_000L,
            fallbackTimeoutMs = 60_000L,
            spriteMaxDailyWhispers = 18,
            spriteAiEnabled = false,
            statementParserAiEnabled = false
        )
        assertEquals("dream-sprite-structured-v2", valid.spritePrimaryTemplateId)
        assertEquals("dream_sprite_backup_v2", valid.spriteFallbackTemplateId)
        assertEquals("statement-parser-v2", valid.statementPrimaryTemplateId)
        assertEquals("statement_parser_fast_v2", valid.statementFallbackTemplateId)
        assertEquals(40_000L, valid.primaryTimeoutMs)
        assertEquals(60_000L, valid.fallbackTimeoutMs)
        assertEquals(18, valid.spriteMaxDailyWhispers)
        assertFalse(valid.spriteAiEnabled)
        assertFalse(valid.statementParserAiEnabled)

        val invalidAndClamped = AiModelConfig.resolve(
            spritePrimaryTemplateId = "-invalid-leading-dash",
            spriteFallbackTemplateId = "has space inside",
            statementPrimaryTemplateId = "path/traversal/bad",
            statementFallbackTemplateId = "a".repeat(65),
            primaryTimeoutMs = 100L,
            fallbackTimeoutMs = 999_999L,
            spriteMaxDailyWhispers = 999,
            spriteAiEnabled = null,
            statementParserAiEnabled = null
        )
        assertEquals(AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID, invalidAndClamped.spritePrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID, invalidAndClamped.spriteFallbackTemplateId)
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID, invalidAndClamped.statementPrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID, invalidAndClamped.statementFallbackTemplateId)
        assertEquals(AiModelConfig.MIN_TIMEOUT_MS, invalidAndClamped.primaryTimeoutMs)
        assertEquals(AiModelConfig.MAX_TIMEOUT_MS, invalidAndClamped.fallbackTimeoutMs)
        assertEquals(AiModelConfig.MAX_SPRITE_MAX_DAILY_WHISPERS, invalidAndClamped.spriteMaxDailyWhispers)
        assertEquals(true, invalidAndClamped.spriteAiEnabled)
        assertEquals(true, invalidAndClamped.statementParserAiEnabled)

        val nonPositiveValues = AiModelConfig.resolve(
            spritePrimaryTemplateId = null,
            spriteFallbackTemplateId = "",
            statementPrimaryTemplateId = "   ",
            statementFallbackTemplateId = null,
            primaryTimeoutMs = 0L,
            fallbackTimeoutMs = -5L,
            spriteMaxDailyWhispers = 0
        )
        assertEquals(AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID, nonPositiveValues.spritePrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID, nonPositiveValues.spriteFallbackTemplateId)
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID, nonPositiveValues.statementPrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID, nonPositiveValues.statementFallbackTemplateId)
        assertEquals(AiModelConfig.DEFAULT_PRIMARY_TIMEOUT_MS, nonPositiveValues.primaryTimeoutMs)
        assertEquals(AiModelConfig.DEFAULT_FALLBACK_TIMEOUT_MS, nonPositiveValues.fallbackTimeoutMs)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_MAX_DAILY_WHISPERS, nonPositiveValues.spriteMaxDailyWhispers)
    }

    @Test
    fun `provider degrades gracefully to DEFAULT when Firebase is not initialized`() = runTest {
        val provider = FirebaseAiModelConfigProvider()
        assertEquals(AiModelConfig.DEFAULT, provider.currentConfig())
        val initialSnapshot = provider.configSnapshot.value
        assertEquals(AiModelConfigSource.UNINITIALIZED, initialSnapshot.source)
        assertEquals(AiModelFetchStatus.UNAVAILABLE, initialSnapshot.lastFetchStatus)
        assertFalse(initialSnapshot.isRefreshing)

        val refreshResult = provider.refreshNow()
        assertEquals(AiModelConfigSource.UNINITIALIZED, refreshResult.snapshot.source)
        assertEquals(AiModelConfig.DEFAULT, refreshResult.snapshot.config)
        assertFalse(refreshResult.snapshot.isRefreshing)
        assertFalse(refreshResult.activatedNewConfig)
        assertNull(refreshResult.errorMessage)
    }

    @Test
    fun `resolveConfigSource distinguishes remote, bundled default, and uninitialized`() {
        assertEquals(
            AiModelConfigSource.UNINITIALIZED,
            FirebaseAiModelConfigProvider.resolveConfigSource(
                sources = listOf(FirebaseRemoteConfig.VALUE_SOURCE_REMOTE),
                firebaseReady = false
            )
        )
        assertEquals(
            AiModelConfigSource.REMOTE,
            FirebaseAiModelConfigProvider.resolveConfigSource(
                sources = listOf(
                    FirebaseRemoteConfig.VALUE_SOURCE_DEFAULT,
                    FirebaseRemoteConfig.VALUE_SOURCE_REMOTE
                ),
                firebaseReady = true
            )
        )
        assertEquals(
            AiModelConfigSource.BUNDLED_DEFAULT,
            FirebaseAiModelConfigProvider.resolveConfigSource(
                sources = listOf(
                    FirebaseRemoteConfig.VALUE_SOURCE_DEFAULT,
                    FirebaseRemoteConfig.VALUE_SOURCE_STATIC
                ),
                firebaseReady = true
            )
        )
    }

    @Test
    fun `mapFetchStatus maps all Firebase Remote Config status codes safely`() {
        assertEquals(
            AiModelFetchStatus.SUCCESS,
            FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_SUCCESS)
        )
        assertEquals(
            AiModelFetchStatus.NO_FETCH_YET,
            FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_NO_FETCH_YET)
        )
        assertEquals(
            AiModelFetchStatus.FAILURE,
            FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_FAILURE)
        )
        assertEquals(
            AiModelFetchStatus.THROTTLED,
            FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_THROTTLED)
        )
        assertEquals(
            AiModelFetchStatus.UNAVAILABLE,
            FirebaseAiModelConfigProvider.mapFetchStatus(999)
        )
    }

    @Test
    fun `remote_config_defaults xml keys and values stay aligned with template constants`() {
        // 兼容 Gradle 從專案根目錄或 app/ 目錄執行測試兩種工作目錄
        val xmlFile = listOf(
            File("src/main/res/xml/remote_config_defaults.xml"),
            File("app/src/main/res/xml/remote_config_defaults.xml")
        ).first { it.exists() }

        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val entries = document.getElementsByTagName("entry")
        val map = buildMap {
            for (i in 0 until entries.length) {
                val entry = entries.item(i)
                val children = entry.childNodes
                var key = ""
                var value = ""
                for (j in 0 until children.length) {
                    when (children.item(j).nodeName) {
                        "key" -> key = children.item(j).textContent.trim()
                        "value" -> value = children.item(j).textContent.trim()
                    }
                }
                if (key.isNotEmpty()) put(key, value)
            }
        }

        assertEquals(FirebaseAiModelConfigProvider.ALL_KEYS, map.keys)
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID,
            map[FirebaseAiModelConfigProvider.KEY_SPRITE_PRIMARY_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID,
            map[FirebaseAiModelConfigProvider.KEY_SPRITE_FALLBACK_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
            map[FirebaseAiModelConfigProvider.KEY_STATEMENT_PRIMARY_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID,
            map[FirebaseAiModelConfigProvider.KEY_STATEMENT_FALLBACK_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_PRIMARY_TIMEOUT_MS.toString(),
            map[FirebaseAiModelConfigProvider.KEY_PRIMARY_TIMEOUT_MS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_FALLBACK_TIMEOUT_MS.toString(),
            map[FirebaseAiModelConfigProvider.KEY_FALLBACK_TIMEOUT_MS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_MAX_DAILY_WHISPERS.toString(),
            map[FirebaseAiModelConfigProvider.KEY_SPRITE_MAX_DAILY_WHISPERS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_AI_ENABLED.toString(),
            map[FirebaseAiModelConfigProvider.KEY_SPRITE_AI_ENABLED]
        )
        assertEquals(
            AiModelConfig.DEFAULT_STATEMENT_PARSER_AI_ENABLED.toString(),
            map[FirebaseAiModelConfigProvider.KEY_STATEMENT_PARSER_AI_ENABLED]
        )
    }
}
