package io.github.bojiunwang.dreambar

import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.data.remote.toFirebaseThinkingLevel
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AiThinkingLevel
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 檔案層級：Test / AI 模型設定與 Firebase Remote Config 預設值驗證測試
 * 套用模式：純單元測試（涵蓋預設值、防呆解析、SDK 映射、未初始化降級與 XML 一致性）
 * 原生 API：JUnit 4、`javax.xml.parsers.DocumentBuilderFactory`
 *
 * 為什麼這樣設計（Why）：
 * Remote Config 屬於雲端可控參數，若 XML 預設鍵名與程式常數拼錯，或遠端誤填無效模型名稱／逾時值，
 * 會導致全體使用者的 AI 功能異常。此測試在每次 CI 建置時自動化把關契約一致性與邊界防護。
 */
class AiModelConfigTest {

    @Test
    fun `default config uses gemini-helium with medium thinking level`() {
        val defaultConfig = AiModelConfig.DEFAULT
        assertEquals("gemini-helium", defaultConfig.primaryModel)
        assertEquals(AiThinkingLevel.MEDIUM, defaultConfig.primaryThinkingLevel)
        assertEquals("gemini-3.5-flash-lite", defaultConfig.fallbackModel)
        assertEquals(AiThinkingLevel.MINIMAL, defaultConfig.fallbackThinkingLevel)
        assertEquals(25_000L, defaultConfig.primaryTimeoutMs)
        assertEquals(35_000L, defaultConfig.fallbackTimeoutMs)
    }

    @Test
    fun `thinking level parses case-insensitively and falls back on invalid values`() {
        assertEquals(AiThinkingLevel.LOW, AiThinkingLevel.fromConfigString(" low ", AiThinkingLevel.HIGH))
        assertEquals(AiThinkingLevel.MEDIUM, AiThinkingLevel.fromConfigString("medium", AiThinkingLevel.LOW))
        assertEquals(AiThinkingLevel.HIGH, AiThinkingLevel.fromConfigString("HiGh", AiThinkingLevel.LOW))
        assertEquals(AiThinkingLevel.MINIMAL, AiThinkingLevel.fromConfigString("MINIMAL", AiThinkingLevel.MEDIUM))
        assertEquals(AiThinkingLevel.MEDIUM, AiThinkingLevel.fromConfigString("", AiThinkingLevel.MEDIUM))
        assertEquals(AiThinkingLevel.MEDIUM, AiThinkingLevel.fromConfigString(null, AiThinkingLevel.MEDIUM))
        assertEquals(AiThinkingLevel.LOW, AiThinkingLevel.fromConfigString("TURBO", AiThinkingLevel.LOW))
    }

    @Test
    fun `resolve applies valid overrides and safely clamps or falls back invalid values`() {
        val valid = AiModelConfig.resolve(
            primaryModel = "  gemini-4-neon  ",
            primaryThinkingLevel = "high",
            fallbackModel = "gemini-4-hydrogen",
            fallbackThinkingLevel = "low",
            primaryTimeoutMs = 40_000L,
            fallbackTimeoutMs = 60_000L
        )
        assertEquals("gemini-4-neon", valid.primaryModel)
        assertEquals(AiThinkingLevel.HIGH, valid.primaryThinkingLevel)
        assertEquals("gemini-4-hydrogen", valid.fallbackModel)
        assertEquals(AiThinkingLevel.LOW, valid.fallbackThinkingLevel)
        assertEquals(40_000L, valid.primaryTimeoutMs)
        assertEquals(60_000L, valid.fallbackTimeoutMs)

        val invalidAndClamped = AiModelConfig.resolve(
            primaryModel = "invalid-model",
            primaryThinkingLevel = "unknown",
            fallbackModel = "gemini-",
            fallbackThinkingLevel = "   ",
            primaryTimeoutMs = 100L,
            fallbackTimeoutMs = 999_999L
        )
        assertEquals(AiModelConfig.DEFAULT_PRIMARY_MODEL, invalidAndClamped.primaryModel)
        assertEquals(AiModelConfig.DEFAULT_PRIMARY_THINKING_LEVEL, invalidAndClamped.primaryThinkingLevel)
        assertEquals(AiModelConfig.DEFAULT_FALLBACK_MODEL, invalidAndClamped.fallbackModel)
        assertEquals(AiModelConfig.DEFAULT_FALLBACK_THINKING_LEVEL, invalidAndClamped.fallbackThinkingLevel)
        assertEquals(AiModelConfig.MIN_TIMEOUT_MS, invalidAndClamped.primaryTimeoutMs)
        assertEquals(AiModelConfig.MAX_TIMEOUT_MS, invalidAndClamped.fallbackTimeoutMs)

        val nonPositiveTimeouts = AiModelConfig.resolve(
            primaryModel = null,
            primaryThinkingLevel = null,
            fallbackModel = null,
            fallbackThinkingLevel = null,
            primaryTimeoutMs = 0L,
            fallbackTimeoutMs = -5L
        )
        assertEquals(AiModelConfig.DEFAULT_PRIMARY_TIMEOUT_MS, nonPositiveTimeouts.primaryTimeoutMs)
        assertEquals(AiModelConfig.DEFAULT_FALLBACK_TIMEOUT_MS, nonPositiveTimeouts.fallbackTimeoutMs)
    }

    @Test
    fun `thinking level maps cleanly to Firebase AI Logic ThinkingLevel`() {
        assertEquals(ThinkingLevel.MINIMAL, AiThinkingLevel.MINIMAL.toFirebaseThinkingLevel())
        assertEquals(ThinkingLevel.LOW, AiThinkingLevel.LOW.toFirebaseThinkingLevel())
        assertEquals(ThinkingLevel.MEDIUM, AiThinkingLevel.MEDIUM.toFirebaseThinkingLevel())
        assertEquals(ThinkingLevel.HIGH, AiThinkingLevel.HIGH.toFirebaseThinkingLevel())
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
    fun `remote_config_defaults xml keys and values stay aligned with constants`() {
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
            AiModelConfig.DEFAULT_PRIMARY_MODEL,
            map[FirebaseAiModelConfigProvider.KEY_PRIMARY_MODEL]
        )
        assertEquals(
            AiModelConfig.DEFAULT_PRIMARY_THINKING_LEVEL.name,
            map[FirebaseAiModelConfigProvider.KEY_PRIMARY_THINKING_LEVEL]
        )
        assertEquals(
            AiModelConfig.DEFAULT_FALLBACK_MODEL,
            map[FirebaseAiModelConfigProvider.KEY_FALLBACK_MODEL]
        )
        assertEquals(
            AiModelConfig.DEFAULT_FALLBACK_THINKING_LEVEL.name,
            map[FirebaseAiModelConfigProvider.KEY_FALLBACK_THINKING_LEVEL]
        )
        assertEquals(
            AiModelConfig.DEFAULT_PRIMARY_TIMEOUT_MS.toString(),
            map[FirebaseAiModelConfigProvider.KEY_PRIMARY_TIMEOUT_MS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_FALLBACK_TIMEOUT_MS.toString(),
            map[FirebaseAiModelConfigProvider.KEY_FALLBACK_TIMEOUT_MS]
        )
    }
}
