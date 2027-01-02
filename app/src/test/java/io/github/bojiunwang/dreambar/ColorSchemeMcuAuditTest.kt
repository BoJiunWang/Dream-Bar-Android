package io.github.bojiunwang.dreambar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.bojiunwang.dreambar.ui.theme.ChartSupplementalDark
import io.github.bojiunwang.dreambar.ui.theme.ChartSupplementalLight
import io.github.bojiunwang.dreambar.ui.theme.DarkColors
import io.github.bojiunwang.dreambar.ui.theme.LightColors
import io.github.bojiunwang.dreambar.ui.theme.StatusAlmostDoneContainerDark
import io.github.bojiunwang.dreambar.ui.theme.StatusAlmostDoneContainerLight
import io.github.bojiunwang.dreambar.ui.theme.StatusOnAlmostDoneContainerDark
import io.github.bojiunwang.dreambar.ui.theme.StatusOnAlmostDoneContainerLight
import io.github.bojiunwang.dreambar.ui.theme.StatusOnPaidOffContainerDark
import io.github.bojiunwang.dreambar.ui.theme.StatusOnPaidOffContainerLight
import io.github.bojiunwang.dreambar.ui.theme.StatusPaidOffContainerDark
import io.github.bojiunwang.dreambar.ui.theme.StatusPaidOffContainerLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * 檔案層級：Test / Material Color Utilities（MCU）色階與 WCAG 對比度自動化守護測試
 * 套用模式：Design Token Regression Test（無模擬器毫秒級驗證）
 *
 * 為什麼這樣設計（Why）：
 * 防止後續手動微調色票時意外破壞 MCU 5 階 Surface Container 單調性、InversePrimary 對稱性、
 * 或導致文字／圖表對比度低於 WCAG AA 標準（文字 ≥ 4.5:1、非文字圖表 ≥ 3.0:1）。
 */
class ColorSchemeMcuAuditTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val lighter = max(la, lb)
        val darker = min(la, lb)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    @Test
    fun lightSurfaceContainerLadder_isStrictlyMonotonicAndDimLowest() {
        val lowest = LightColors.surfaceContainerLowest.luminance()
        val surface = LightColors.surface.luminance()
        val low = LightColors.surfaceContainerLow.luminance()
        val container = LightColors.surfaceContainer.luminance()
        val high = LightColors.surfaceContainerHigh.luminance()
        val highest = LightColors.surfaceContainerHighest.luminance()
        val dim = LightColors.surfaceDim.luminance()

        assertTrue("Lowest > Surface", lowest > surface)
        assertTrue("Surface > Low", surface > low)
        assertTrue("Low > Container", low > container)
        assertTrue("Container > High", container > high)
        assertTrue("High > Highest", high > highest)
        assertTrue("Highest > Dim", highest > dim)
    }

    @Test
    fun darkSurfaceContainerLadder_isStrictlyMonotonic() {
        val lowest = DarkColors.surfaceContainerLowest.luminance()
        val dim = DarkColors.surfaceDim.luminance()
        val low = DarkColors.surfaceContainerLow.luminance()
        val container = DarkColors.surfaceContainer.luminance()
        val high = DarkColors.surfaceContainerHigh.luminance()
        val highest = DarkColors.surfaceContainerHighest.luminance()
        val bright = DarkColors.surfaceBright.luminance()

        assertTrue("Lowest < Dim", lowest < dim)
        assertTrue("Dim < Low", dim < low)
        assertTrue("Low < Container", low < container)
        assertTrue("Container < High", container < high)
        assertTrue("High < Highest", high < highest)
        assertTrue("Highest < Bright", highest < bright)
    }

    @Test
    fun inversePrimary_matchesOppositeThemePrimary() {
        assertEquals(Color(0xFF1953D6), LightColors.primary)
        assertEquals(Color(0xFFB6C8FF), DarkColors.primary)
        assertEquals(DarkColors.primary, LightColors.inversePrimary)
        assertEquals(LightColors.primary, DarkColors.inversePrimary)
    }

    @Test
    fun primaryAndSemanticTextPairs_meetWcagAaContrast() {
        val pairs = listOf(
            "Light primary/onPrimary" to (LightColors.primary to LightColors.onPrimary),
            "Light primaryContainer/onPrimaryContainer" to (LightColors.primaryContainer to LightColors.onPrimaryContainer),
            "Light secondary/onSecondary" to (LightColors.secondary to LightColors.onSecondary),
            "Light tertiary/onTertiary" to (LightColors.tertiary to LightColors.onTertiary),
            "Light surface/onSurface" to (LightColors.surface to LightColors.onSurface),
            "Light surface/onSurfaceVariant" to (LightColors.surface to LightColors.onSurfaceVariant),
            "Light error/onError" to (LightColors.error to LightColors.onError),
            "Light errorContainer/onErrorContainer" to (LightColors.errorContainer to LightColors.onErrorContainer),
            "Light paidOffContainer/on" to (StatusPaidOffContainerLight to StatusOnPaidOffContainerLight),
            "Light almostDoneContainer/on" to (StatusAlmostDoneContainerLight to StatusOnAlmostDoneContainerLight),
            "Dark primary/onPrimary" to (DarkColors.primary to DarkColors.onPrimary),
            "Dark primaryContainer/onPrimaryContainer" to (DarkColors.primaryContainer to DarkColors.onPrimaryContainer),
            "Dark surface/onSurface" to (DarkColors.surface to DarkColors.onSurface),
            "Dark surface/onSurfaceVariant" to (DarkColors.surface to DarkColors.onSurfaceVariant),
            "Dark error/onError" to (DarkColors.error to DarkColors.onError),
            "Dark errorContainer/onErrorContainer" to (DarkColors.errorContainer to DarkColors.onErrorContainer),
            "Dark paidOffContainer/on" to (StatusPaidOffContainerDark to StatusOnPaidOffContainerDark),
            "Dark almostDoneContainer/on" to (StatusAlmostDoneContainerDark to StatusOnAlmostDoneContainerDark)
        )
        pairs.forEach { (label, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$label contrast $ratio must be >= 4.5", ratio >= 4.5f)
        }
    }

    @Test
    fun supplementalChartPalettes_meetNonText3to1Contrast() {
        ChartSupplementalLight.forEachIndexed { idx, color ->
            val ratio = contrastRatio(color, LightColors.surface)
            assertTrue("ChartSupplementalLight[$idx] contrast $ratio must be >= 3.0", ratio >= 3.0f)
        }
        ChartSupplementalDark.forEachIndexed { idx, color ->
            val ratio = contrastRatio(color, DarkColors.surface)
            assertTrue("ChartSupplementalDark[$idx] contrast $ratio must be >= 3.0", ratio >= 3.0f)
        }
    }
}
