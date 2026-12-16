package io.github.bojiunwang.dreambar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.printToString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.widget.DreamWidgetConfigScreen
import io.github.bojiunwang.dreambar.widget.DreamWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.DreamWidgetLivePreviewCard
import io.github.bojiunwang.dreambar.widget.DreamWidgetSnapshot
import io.github.bojiunwang.dreambar.widget.WidgetPreviewSize
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 桌面小工具設定頁與 4×2 即時預覽 Compose UI 回歸測試
 * 套用模式：Compose Test Rule (`createComposeRule`) + TextLayoutResult 截斷驗證
 *
 * 為什麼這樣設計（Why）：
 * 1. 確保小工具設定頁提供「跟隨 App 主題設定」開關（`widget_toggle_follow_app_theme`）且可正常切換。
 * 2. 確保 4×2 即時預覽在一般手機窄寬度（280dp 預覽卡片寬度，相當於 360dp 螢幕扣除頁面與卡片邊距）下，
 *    不論顯示標準金額（NT$17,116 / NT$67,422）或大額 7 位數金額（NT$128,600 / NT$1,684,200），
 *    「本月夢想投入」與「待解鎖金額」數字皆完整呈現，無水平省略截斷（`hasVisualOverflow == false`）亦無垂直裁切。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class WidgetConfigAndPreviewUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun widgetConfigScreen_displaysAndTogglesFollowAppThemeSwitch() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DreamWidgetConfigScreen(
                    appWidgetId = -1,
                    isTemplateMode = true,
                    appPreferences = AppPreferences(
                        themeMode = ThemeMode.DARK,
                        dynamicColorEnabled = false
                    ),
                    onBack = {},
                    onSavedWidget = {}
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToKey("content_toggles")
        composeRule.onNodeWithTag("widget_toggle_mortgages", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNode(hasScrollAction()).performScrollToKey("behavior_toggles")
        composeRule.onNodeWithText("外觀與操作設定").assertIsDisplayed()
        val toggle = composeRule.onNodeWithTag("widget_toggle_follow_app_theme")
        toggle.assertIsDisplayed()
        toggle.assertIsOff()

        toggle.performClick()
        toggle.assertIsOn()
    }

    @Test
    fun livePreview4x2_rendersFullKpiCurrencyAmountsWithoutHorizontalOrVerticalClipping() {
        val largeAmountSnapshot = DreamWidgetSnapshot(
            monthlyDueTotal = 128_600L,
            remainingDebtTotal = 1_684_200L,
            overallProgress = 0.61f,
            estimatedPayoffMonth = "2027-09",
            nextMonthFreedAmount = 12_400L,
            activeCount = 9,
            paidOffCount = 4,
            hasAnyRecord = true,
            isAllPaidOff = false,
            updatedTimeText = "11:03"
        )
        val denseConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = true,
            showProgressBar = true,
            showEstimatedPayoff = true,
            showNextMonthFreed = true,
            showBankSummary = true,
            showQuickActions = true
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                // 模擬 360dp 窄螢幕扣除 LazyColumn + ExpressiveCard + Preview 外框後的實際預覽寬度（280dp）
                Box(modifier = Modifier.width(280.dp)) {
                    DreamWidgetLivePreviewCard(
                        snapshot = largeAmountSnapshot,
                        config = denseConfig,
                        previewSize = WidgetPreviewSize.WIDE_4X2,
                        dreamSpriteEnabled = false
                    )
                }
            }
        }

        val monthlyNode = composeRule.onNodeWithTag("widget_preview_monthly_due_value")
        val remainingNode = composeRule.onNodeWithTag("widget_preview_remaining_debt_value")

        val mNode = monthlyNode.fetchSemanticsNode()
        val rNode = remainingNode.fetchSemanticsNode()
        assertTrue(
            "monthly bounds=${mNode.boundsInRoot}, size=${mNode.size}; remaining bounds=${rNode.boundsInRoot}, size=${rNode.size}\n" +
                composeRule.onRoot().printToString(),
            mNode.size.height > 0 && mNode.size.width > 0 && rNode.size.height > 0 && rNode.size.width > 0
        )

        monthlyNode.assertIsDisplayed()
        remainingNode.assertIsDisplayed()

        // 驗證兩個數字 TextLayoutResult 皆無視覺溢位（不截斷、不出現省略號）且具備完整未壓扁行高
        listOf(
            "本月夢想投入" to monthlyNode,
            "待解鎖金額" to remainingNode
        ).forEach { (label, node) ->
            val layouts = mutableListOf<TextLayoutResult>()
            val semanticsNode = node.fetchSemanticsNode()
            val action = semanticsNode.config[SemanticsActions.GetTextLayoutResult].action
            assertTrue("$label 應提供 TextLayoutResult", action?.invoke(layouts) == true)
            assertTrue("$label 應包含版面量測結果", layouts.isNotEmpty())
            val layout = layouts.first()
            assertFalse("$label 金額不應產生水平截斷或溢位", layout.didOverflowWidth)
            assertFalse("$label 金額不應產生垂直裁切溢位", layout.didOverflowHeight)
            assertFalse("$label 金額不應有任何視覺溢位", layout.hasVisualOverflow)

            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(
                "$label 渲染高度 (${bounds.height}) 應足以完整顯示金額數字",
                bounds.height >= 14.dp
            )
        }
    }
}
