package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import io.github.bojiunwang.dreambar.ui.theme.resolveExpressiveTypography
import io.github.bojiunwang.dreambar.ui.theme.resolveOpticalFontSizeScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Unit Test（Robolectric）— 多字體光學視覺大小正規化驗證
 * 套用模式：Arrange-Act-Assert
 *
 * 驗證重點：
 * 1. 基準組合（Inter + 思源黑體 Noto Sans TC）在雙語系下倍率精確為 1.000f，既有排版不變。
 * 2. 全部 9 組英數×中文組合之倍率皆落在安全夾限 [0.94f, 1.08f] 內且具正確單調性。
 * 3. Typography 所有主要槽位滿足 lineHeight > fontSize，且繁中字體選單包含「思源黑體」。
 */
@RunWith(RobolectricTestRunner::class)
class FontOpticalScaleTest {

    @Test
    fun baselineCombination_keepsExactOneScaleAndDefaultFontSizes() {
        assertEquals(
            1.000f,
            resolveOpticalFontSizeScale(LatinFontOption.INTER, CjkFontOption.NOTO_SANS_TC, isCjkLocale = true),
            0.0001f
        )
        assertEquals(
            1.000f,
            resolveOpticalFontSizeScale(LatinFontOption.INTER, CjkFontOption.NOTO_SANS_TC, isCjkLocale = false),
            0.0001f
        )
        val zhBaseline = resolveExpressiveTypography(
            LatinFontOption.INTER,
            CjkFontOption.NOTO_SANS_TC,
            isCjkLocale = true
        )
        assertEquals(14.sp, zhBaseline.bodyMedium.fontSize)
        assertEquals(20.sp, zhBaseline.titleLarge.fontSize)
    }

    @Test
    fun allCombinations_stayWithinSafeBoundsAndKeepMonotonicOrdering() {
        listOf(true, false).forEach { isCjk ->
            LatinFontOption.entries.forEach { latin ->
                val noto = resolveOpticalFontSizeScale(latin, CjkFontOption.NOTO_SANS_TC, isCjk)
                val huninn = resolveOpticalFontSizeScale(latin, CjkFontOption.HUNINN, isCjk)
                val iansui = resolveOpticalFontSizeScale(latin, CjkFontOption.IANSUI, isCjk)
                assertTrue("Expected IANSUI > HUNINN > NOTO_SANS_TC for $latin (isCjk=$isCjk)", iansui > huninn && huninn > noto)
            }

            CjkFontOption.entries.forEach { cjk ->
                val inter = resolveOpticalFontSizeScale(LatinFontOption.INTER, cjk, isCjk)
                val varela = resolveOpticalFontSizeScale(LatinFontOption.VARELA_ROUND, cjk, isCjk)
                val quicksand = resolveOpticalFontSizeScale(LatinFontOption.QUICKSAND, cjk, isCjk)
                assertTrue("Expected QUICKSAND > VARELA_ROUND > INTER for $cjk (isCjk=$isCjk)", quicksand > varela && varela > inter)
            }

            LatinFontOption.entries.forEach { latin ->
                CjkFontOption.entries.forEach { cjk ->
                    val scale = resolveOpticalFontSizeScale(latin, cjk, isCjk)
                    assertTrue("Scale $scale out of bounds for $latin + $cjk", scale in 0.94f..1.08f)

                    val typo = resolveExpressiveTypography(latin, cjk, isCjk)
                    assertTrue(typo.titleLarge.lineHeight.value > typo.titleLarge.fontSize.value)
                    assertTrue(typo.bodyMedium.lineHeight.value > typo.bodyMedium.fontSize.value)
                    assertTrue(typo.labelSmall.lineHeight.value > typo.labelSmall.fontSize.value)

                    if (cjk == CjkFontOption.IANSUI) {
                        assertTrue(
                            "Iansui combination $latin + $cjk should scale above 14sp",
                            typo.bodyMedium.fontSize.value > 14f
                        )
                    }
                }
            }
        }
    }

    @Config(qualifiers = "zh-rTW")
    @Test
    fun notoSansTcLocalizedLabel_includesTraditionalChineseName() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val label = context.getString(R.string.font_cjk_noto_sans_tc)
        assertTrue("Expected Noto Sans TC label to include 思源黑體, got: $label", label.contains("思源黑體"))
    }
}
