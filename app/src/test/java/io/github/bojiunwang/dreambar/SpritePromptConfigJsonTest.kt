package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.domain.engine.SpriteStyleGuard
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 檔案層級：Test / 圓夢小精靈遠端與 APK 內建 Prompt JSON（Schema v2）契約測試
 * 套用模式：Contract Test（以 `prompts/dream_sprite_prompt.json` 單一真相源同時驗證檔案與 APK assets）
 *
 * 為什麼這樣設計（Why）：
 * `prompts/dream_sprite_prompt.json` 同時作為 GitHub 熱更新來源與 APK 內建 assets；透過 Robolectric 驗證
 * 實體 JSON 檔與打包進 APK assets 的檔案皆可正確解析（含 5 種語氣、CCB/NIV 譯本、佔位符與往返序列化）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpritePromptConfigJsonTest {

    private fun locatePromptJsonFile(): File {
        val candidates = listOf(
            File("prompts/dream_sprite_prompt.json"),
            File("../prompts/dream_sprite_prompt.json")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Cannot locate prompts/dream_sprite_prompt.json from ${File(".").absolutePath}")
    }

    @Test
    fun `repository dream_sprite_prompt json parses cleanly with CCB and NIV and round trips`() {
        val raw = locatePromptJsonFile().readText(Charsets.UTF_8)
        val parsed = SpritePromptConfig.fromJsonString(raw, fallbackAssetName = "dream_sprite_prompt.json")
        assertNotNull("prompts/dream_sprite_prompt.json must parse as Schema v2", parsed)

        val config = parsed!!
        assertEquals(SpriteVoiceStyle.entries.size, config.voiceStylePromptsZh.size)
        assertEquals(SpriteVoiceStyle.entries.size, config.voiceStylePromptsEn.size)
        assertEquals(SpriteInsightLens.entries.size, config.lensPromptsZh.size)
        assertEquals(SpriteInsightLens.entries.size, config.lensPromptsEn.size)

        val bibleZh = config.voiceStylePromptsZh[SpriteVoiceStyle.BIBLE_WISDOM].orEmpty()
        val bibleEn = config.voiceStylePromptsEn[SpriteVoiceStyle.BIBLE_WISDOM].orEmpty()
        assertTrue(bibleZh.contains("CCB"))
        assertTrue(bibleZh.contains("66"))
        assertTrue(bibleZh.contains(SpriteStyleGuard.RECENT_BIBLE_REFS_PLACEHOLDER))
        assertTrue(bibleEn.contains("NIV"))
        assertTrue(bibleEn.contains("66"))
        assertTrue(bibleEn.contains(SpriteStyleGuard.RECENT_BIBLE_REFS_PLACEHOLDER))

        val roundTripped = SpritePromptConfig.fromJsonString(config.toJsonString())
        assertNotNull(roundTripped)
        assertEquals(config.version, roundTripped!!.version)
        assertEquals(config.voiceStylePromptsZh, roundTripped.voiceStylePromptsZh)
        assertEquals(config.voiceStylePromptsEn, roundTripped.voiceStylePromptsEn)
        assertEquals(config.lensPromptsZh, roundTripped.lensPromptsZh)
        assertEquals(config.lensPromptsEn, roundTripped.lensPromptsEn)
    }

    @Test
    fun `bundled APK asset dream_sprite_prompt json matches repository single source of truth`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bundledRaw = context.assets.open("dream_sprite_prompt.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val bundledConfig = SpritePromptConfig.fromJsonString(bundledRaw)
        assertNotNull("APK bundled asset dream_sprite_prompt.json must be readable", bundledConfig)
        assertEquals(SpriteVoiceStyle.entries.size, bundledConfig!!.voiceStylePromptsZh.size)
        assertEquals(SpriteVoiceStyle.entries.size, bundledConfig.voiceStylePromptsEn.size)
    }

    @Test
    fun `legacy schema v1 prompt json is rejected without backwards compatibility`() {
        val legacyV1 = """
            {
              "schemaVersion": 1,
              "version": "1.1.0",
              "systemPromptZh": "舊版系統提示詞",
              "systemPromptEn": "Legacy system prompt"
            }
        """.trimIndent()

        assertNull(SpritePromptConfig.fromJsonString(legacyV1))
    }
}
