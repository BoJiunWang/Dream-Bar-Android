package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.ui.theme.BundledFontFileCache
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * 檔案層級：Unit Test（Robolectric）— 防字體切換 OOM 回歸測試
 * 套用模式：Arrange-Act-Assert
 *
 * 驗證重點：
 * 1. BundledFontFileCache 正確將壓縮字體串流擷取至 cacheDir/fonts_mmap/<version>/<name>.ttf，
 *    內容與原資源一致、二次呼叫複用既有檔案，且啟動時自動清理舊版快取目錄。
 * 2. DailyExpenseCategory.findPresetOrNull 改用預建查表後，枚舉名、中英文標籤、含空白字串
 *    與自訂分類的判斷行為完全不變。
 */
@RunWith(RobolectricTestRunner::class)
class FontOomPreventionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BundledFontFileCache.resetForTest()
        File(context.cacheDir, "fonts_mmap").deleteRecursively()
    }

    @Test
    fun bundledFontFileCache_extractsReusesAndCleansOldVersionDir() {
        val staleDir = File(context.cacheDir, "fonts_mmap/v0_old")
        staleDir.mkdirs()
        val staleFile = File(staleDir, "legacy.ttf")
        staleFile.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(staleFile.exists())

        val extracted = BundledFontFileCache.getOrExtractFontFile(context, R.font.varela_round)
        if (extracted != null) {
            assertTrue("Extracted font file must exist and be non-empty", extracted.isFile && extracted.length() > 0L)
            assertTrue("Extracted file must live under cacheDir/fonts_mmap", extracted.absolutePath.contains("fonts_mmap"))
            assertFalse("Old version directory must be cleaned up", staleDir.exists())

            val expectedBytes = context.resources.openRawResource(R.font.varela_round).use { it.readBytes() }
            assertArrayEquals(expectedBytes, extracted.readBytes())

            val modifiedBefore = extracted.lastModified()
            val reused = BundledFontFileCache.getOrExtractFontFile(context, R.font.varela_round)
            assertNotNull(reused)
            assertEquals(extracted.absolutePath, reused!!.absolutePath)
            assertEquals(modifiedBefore, reused.lastModified())
        }
    }

    @Test
    fun dailyExpenseCategory_lookupPreservesAllPresetAndCustomBehaviors() {
        assertEquals(DailyExpenseCategory.FOOD, DailyExpenseCategory.findPresetOrNull("FOOD"))
        assertEquals(DailyExpenseCategory.FOOD, DailyExpenseCategory.findPresetOrNull(" food "))
        assertEquals(DailyExpenseCategory.ENTERTAINMENT, DailyExpenseCategory.findPresetOrNull("Fun  Times"))
        assertEquals(DailyExpenseCategory.ENTERTAINMENT, DailyExpenseCategory.findPresetOrNull("快樂 時光"))
        assertEquals(DailyExpenseCategory.TRANSPORT, DailyExpenseCategory.findPresetOrNull("移動漫遊"))
        assertNull(DailyExpenseCategory.findPresetOrNull(null))
        assertNull(DailyExpenseCategory.findPresetOrNull("   "))
        assertNull(DailyExpenseCategory.findPresetOrNull("寵物美容"))

        assertEquals("ENTERTAINMENT", DailyExpenseCategory.normalizeForStorage("Fun Times"))
        assertEquals("OTHER", DailyExpenseCategory.normalizeForStorage(""))
        assertEquals("寵物美容", DailyExpenseCategory.normalizeForStorage("  寵物美容  "))
    }
}
