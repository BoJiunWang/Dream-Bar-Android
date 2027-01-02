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
 * 測試層級：JVM Unit Test — Firebase Server Prompt Template 路由設定（11 組鍵）與 XML 預設值一致性。
 */
class AiModelConfigTest {

    @Test
    fun `default config routes sprite scoped, follow-up, and statement templates`() {
        val defaultConfig = AiModelConfig.DEFAULT
        assertEquals("dream-sprite-scoped-v2", defaultConfig.spriteScopedPrimaryTemplateId)
        assertEquals("dream-sprite-scoped-fallback-v2", defaultConfig.spriteScopedFallbackTemplateId)
        assertEquals("dream-sprite-followup-v1", defaultConfig.spriteFollowUpPrimaryTemplateId)
        assertEquals("dream-sprite-followup-fallback-v1", defaultConfig.spriteFollowUpFallbackTemplateId)
        assertEquals("statement-parser-v1", defaultConfig.statementPrimaryTemplateId)
        assertEquals("statement-parser-fallback-v1", defaultConfig.statementFallbackTemplateId)
        assertEquals(25_000L, defaultConfig.primaryTimeoutMs)
        assertEquals(35_000L, defaultConfig.fallbackTimeoutMs)
        assertEquals(10, defaultConfig.spriteMaxDailyWhispers)
        assertEquals(true, defaultConfig.spriteAiEnabled)
        assertEquals(true, defaultConfig.statementParserAiEnabled)
    }

    @Test
    fun `resolve applies valid overrides and safely clamps or falls back invalid values`() {
        val valid = AiModelConfig.resolve(
            spriteScopedPrimaryTemplateId = "  dream-sprite-scoped-v3  ",
            spriteScopedFallbackTemplateId = "dream_sprite_scoped_backup_v3",
            spriteFollowUpPrimaryTemplateId = "dream-sprite-followup-v2",
            spriteFollowUpFallbackTemplateId = "dream_sprite_followup_backup_v2",
            statementPrimaryTemplateId = "statement-parser-v2",
            statementFallbackTemplateId = "statement_parser_fast_v2",
            primaryTimeoutMs = 40_000L,
            fallbackTimeoutMs = 60_000L,
            spriteMaxDailyWhispers = 18,
            spriteAiEnabled = false,
            statementParserAiEnabled = false
        )
        assertEquals("dream-sprite-scoped-v3", valid.spriteScopedPrimaryTemplateId)
        assertEquals("dream_sprite_scoped_backup_v3", valid.spriteScopedFallbackTemplateId)
        assertEquals("dream-sprite-followup-v2", valid.spriteFollowUpPrimaryTemplateId)
        assertEquals("dream_sprite_followup_backup_v2", valid.spriteFollowUpFallbackTemplateId)
        assertEquals("statement-parser-v2", valid.statementPrimaryTemplateId)
        assertEquals("statement_parser_fast_v2", valid.statementFallbackTemplateId)
        assertEquals(40_000L, valid.primaryTimeoutMs)
        assertEquals(60_000L, valid.fallbackTimeoutMs)
        assertEquals(18, valid.spriteMaxDailyWhispers)
        assertFalse(valid.spriteAiEnabled)
        assertFalse(valid.statementParserAiEnabled)

        val invalidAndClamped = AiModelConfig.resolve(
            spriteScopedPrimaryTemplateId = "-invalid-leading-dash",
            spriteScopedFallbackTemplateId = "has space inside",
            spriteFollowUpPrimaryTemplateId = "bad/slash",
            spriteFollowUpFallbackTemplateId = "a".repeat(65),
            statementPrimaryTemplateId = "path/traversal/bad",
            statementFallbackTemplateId = "",
            primaryTimeoutMs = 100L,
            fallbackTimeoutMs = 999_999L,
            spriteMaxDailyWhispers = 999
        )
        assertEquals(AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID, invalidAndClamped.spriteScopedPrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID, invalidAndClamped.spriteScopedFallbackTemplateId)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID, invalidAndClamped.spriteFollowUpPrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID, invalidAndClamped.spriteFollowUpFallbackTemplateId)
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID, invalidAndClamped.statementPrimaryTemplateId)
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID, invalidAndClamped.statementFallbackTemplateId)
        assertEquals(AiModelConfig.MIN_TIMEOUT_MS, invalidAndClamped.primaryTimeoutMs)
        assertEquals(AiModelConfig.MAX_TIMEOUT_MS, invalidAndClamped.fallbackTimeoutMs)
        assertEquals(AiModelConfig.MAX_SPRITE_MAX_DAILY_WHISPERS, invalidAndClamped.spriteMaxDailyWhispers)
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
        assertEquals(AiModelFetchStatus.SUCCESS, FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_SUCCESS))
        assertEquals(AiModelFetchStatus.NO_FETCH_YET, FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_NO_FETCH_YET))
        assertEquals(AiModelFetchStatus.FAILURE, FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_FAILURE))
        assertEquals(AiModelFetchStatus.THROTTLED, FirebaseAiModelConfigProvider.mapFetchStatus(FirebaseRemoteConfig.LAST_FETCH_STATUS_THROTTLED))
        assertEquals(AiModelFetchStatus.UNAVAILABLE, FirebaseAiModelConfigProvider.mapFetchStatus(999))
    }

    @Test
    fun `remote_config_defaults xml keys and values match exact 11 keys`() {
        val xmlFile = listOf(
            File("src/main/res/xml/remote_config_defaults.xml"),
            File("app/src/main/res/xml/remote_config_defaults.xml")
        ).first { it.exists() }

        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val entries = document.getElementsByTagName("entry")
        val map = buildMap {
            for (i in 0 until entries.length) {
                val children = entries.item(i).childNodes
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

        assertEquals(11, FirebaseAiModelConfigProvider.ALL_KEYS.size)
        assertEquals(FirebaseAiModelConfigProvider.ALL_KEYS, map.keys)
        assertEquals(AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID, map[FirebaseAiModelConfigProvider.KEY_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID])
        assertEquals(AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID, map[FirebaseAiModelConfigProvider.KEY_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID])
        assertEquals(AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID, map[FirebaseAiModelConfigProvider.KEY_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID])
        assertEquals(AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID, map[FirebaseAiModelConfigProvider.KEY_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID])
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID, map[FirebaseAiModelConfigProvider.KEY_STATEMENT_PRIMARY_TEMPLATE_ID])
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID, map[FirebaseAiModelConfigProvider.KEY_STATEMENT_FALLBACK_TEMPLATE_ID])
        assertEquals(AiModelConfig.DEFAULT_PRIMARY_TIMEOUT_MS.toString(), map[FirebaseAiModelConfigProvider.KEY_PRIMARY_TIMEOUT_MS])
        assertEquals(AiModelConfig.DEFAULT_FALLBACK_TIMEOUT_MS.toString(), map[FirebaseAiModelConfigProvider.KEY_FALLBACK_TIMEOUT_MS])
        assertEquals(AiModelConfig.DEFAULT_SPRITE_MAX_DAILY_WHISPERS.toString(), map[FirebaseAiModelConfigProvider.KEY_SPRITE_MAX_DAILY_WHISPERS])
        assertEquals(AiModelConfig.DEFAULT_SPRITE_AI_ENABLED.toString(), map[FirebaseAiModelConfigProvider.KEY_SPRITE_AI_ENABLED])
        assertEquals(AiModelConfig.DEFAULT_STATEMENT_PARSER_AI_ENABLED.toString(), map[FirebaseAiModelConfigProvider.KEY_STATEMENT_PARSER_AI_ENABLED])
    }
}
