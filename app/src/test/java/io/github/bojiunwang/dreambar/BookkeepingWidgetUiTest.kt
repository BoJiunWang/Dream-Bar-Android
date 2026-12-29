package io.github.bojiunwang.dreambar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.screens.ToolsSettingsScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetCategoryAlert
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetCreditCardItem
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetLivePreviewCard
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetRecentItem
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetSnapshot
import io.github.bojiunwang.dreambar.widget.DailyBookkeepingWidgetConfigScreen
import io.github.bojiunwang.dreambar.widget.WidgetPreviewSize
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 日常記帳快手小工具設定頁、即時預覽溢位與工具箱整合 UI 測試
 * 套用模式：Compose Test Rule (`createComposeRule`) + TextLayoutResult 截斷驗證
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證 `DailyBookkeepingWidgetConfigScreen` 開關切換與「至少保留 1 個內容區塊」防呆提示。
 * 2. 驗證 `BookkeepingWidgetLivePreviewCard` 在 280dp 窄寬度與 7 位數大額下，
 *    2×2、4×2、4×4 關鍵標題與金額皆無水平截斷（`hasVisualOverflow == false`）。
 * 3. 驗證 `ToolsSettingsScreen` 並列呈現「日常記帳快手」自訂與一鍵釘選按鈕。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class BookkeepingWidgetUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun largeAmountSnapshot(): BookkeepingWidgetSnapshot = BookkeepingWidgetSnapshot(
        todayTotal = 128_600L,
        todayCount = 9,
        monthTotal = 1_250_000L,
        monthExpenseCount = 62,
        monthIncomeTotal = 2_400_000L,
        monthNetBalance = -1_250_000L,
        monthlyBudget = 1_100_000L,
        budgetUsageRatio = 1_250_000f / 1_100_000f,
        budgetStatus = DailyBudgetStatus.EXCEEDED,
        remainingBudget = 0L,
        overBudgetAmount = 150_000L,
        suggestedDailyAllowance = null,
        totalNetAssets = 1_864_000L,
        totalAssetBalance = 2_000_000L,
        totalCreditCardDebt = 136_000L,
        unpaidCreditCards = listOf(
            BookkeepingWidgetCreditCardItem("c1", "國泰卡", 86_000L),
            BookkeepingWidgetCreditCardItem("c2", "玉山卡", 50_000L)
        ),
        categoryAlerts = listOf(
            BookkeepingWidgetCategoryAlert(
                categoryKey = DailyExpenseCategory.FOOD.name,
                displayLabel = "餐飲美食",
                budgetAmount = 10_000L,
                spentAmount = 12_400L,
                usageRatio = 1.24f,
                status = DailyBudgetStatus.EXCEEDED,
                overAmount = 2_400L
            )
        ),
        quickTemplates = listOf(
            DailyQuickTemplate(id = "t1", title = "拿鐵", amount = 85L, category = DailyExpenseCategory.FOOD.name, paymentMethod = DailyPaymentMethod.MOBILE_PAY),
            DailyQuickTemplate(id = "t2", title = "便當", amount = 120L, category = DailyExpenseCategory.FOOD.name, paymentMethod = DailyPaymentMethod.CASH),
            DailyQuickTemplate(id = "t3", title = "捷運", amount = 30L, category = DailyExpenseCategory.TRANSPORT.name, paymentMethod = DailyPaymentMethod.MOBILE_PAY)
        ),
        recentExpenses = listOf(
            BookkeepingWidgetRecentItem("r1", "冰拿鐵", "咖啡", "現金", "06/15", 85L)
        ),
        hasAnyRecord = true,
        updatedTimeText = "14:30"
    )

    private fun assertNoVisualOverflow(tag: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val action = node.config[SemanticsActions.GetTextLayoutResult].action
        assertTrue("找不到 $tag 的 GetTextLayoutResult", action != null)
        val invoked = action?.invoke(layouts) == true
        assertTrue("$tag 應成功取得 TextLayoutResult", invoked && layouts.isNotEmpty())
        assertFalse("$tag 不可發生水平截斷或溢位", layouts.first().hasVisualOverflow)
    }

    @Test
    fun configScreen_togglesFollowThemeAndEnforcesMinOneContentSection() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DailyBookkeepingWidgetConfigScreen(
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

        // 先關閉其他 5 項，驗證最後 1 項「今日花費與預算」無法再關閉
        // ExpressiveSwitchRow 將 toggleable 掛在外層列（含標題文字），而 switchModifier 落在內層 Switch 子節點
        composeRule.onNode(hasScrollAction()).performScrollToKey("content_toggles")
        listOf(
            "本月收入、支出與淨結餘",
            "帳戶總淨資產與各銀行待繳卡費",
            "常用消費快捷模板一鍵入帳",
            "分類預算警示",
            "近期消費明細"
        ).forEach { title ->
            composeRule.onNodeWithText(title)
                .performScrollTo()
                .performClick()
                .assertIsOff()
        }

        composeRule.onNodeWithText("今日花費、本月支出與每日可用")
            .performScrollTo()
            .performClick()
            .assertIsOn()

        // 切換外觀設定中的「跟隨 App 主題設定」
        composeRule.onNode(hasScrollAction()).performScrollToKey("behavior_toggles")
        val themeToggle = composeRule.onNodeWithText("跟隨 App 主題設定")
        themeToggle.assertIsOff()
        themeToggle.performClick()
        themeToggle.assertIsOn()
    }

    @Test
    fun livePreview2x2_4x2_4x4_largeAmountsDoNotOverflow() {
        val snapshot = largeAmountSnapshot()
        val config = BookkeepingWidgetDisplayConfig.DEFAULT
        var currentSize by mutableStateOf(WidgetPreviewSize.COMPACT_2X2)

        composeRule.setContent {
            InstallmentLedgerTheme(
                themeMode = ThemeMode.LIGHT,
                dynamicColor = false,
                language = AppLanguage.ZH_TW
            ) {
                Box(modifier = Modifier.width(280.dp)) {
                    BookkeepingWidgetLivePreviewCard(
                        snapshot = snapshot,
                        config = config,
                        previewSize = currentSize
                    )
                }
            }
        }

        WidgetPreviewSize.entries.forEach { size ->
            composeRule.runOnIdle { currentSize = size }
            composeRule.waitForIdle()
            assertNoVisualOverflow("bk_preview_title")
            assertNoVisualOverflow("bk_preview_today_amount")
            if (size != WidgetPreviewSize.COMPACT_2X2) {
                assertNoVisualOverflow("bk_preview_net_assets_amount")
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "en")
    fun livePreview4x2_englishNarrowWidthDoesNotOverflow() {
        composeRule.setContent {
            InstallmentLedgerTheme(
                themeMode = ThemeMode.LIGHT,
                dynamicColor = false,
                language = AppLanguage.EN
            ) {
                Box(modifier = Modifier.width(280.dp)) {
                    BookkeepingWidgetLivePreviewCard(
                        snapshot = largeAmountSnapshot(),
                        config = BookkeepingWidgetDisplayConfig.DEFAULT,
                        previewSize = WidgetPreviewSize.WIDE_4X2
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertNoVisualOverflow("bk_preview_title")
        assertNoVisualOverflow("bk_preview_today_amount")
        assertNoVisualOverflow("bk_preview_net_assets_amount")
    }

    @Test
    fun toolsSettingsScreen_displaysDailyQuickLedgerWidgetCardAndButtons() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                ToolsSettingsScreen(
                    uiState = LedgerUiState(),
                    preferences = AppPreferences(),
                    userEmail = null,
                    userName = null,
                    isSigningIn = false,
                    onGoogleSignInClick = {},
                    onSignOutClick = {},
                    onMigrateGuestClick = {},
                    onThemeChange = {},
                    onDynamicColorToggle = {},
                    onLatinFontChange = {},
                    onCjkFontChange = {},
                    onLanguageChange = {},
                    onGlobalReminderToggle = {},
                    onReminderLeadDaysChange = {},
                    onManageBanksClick = {},
                    onDeleteBank = { _, _ -> },
                    onAddCustomCategory = {},
                    onDeleteCustomCategory = {},
                    updateState = AppUpdateState.Idle,
                    onAutoCheckUpdatesToggle = {},
                    onCheckForUpdate = {},
                    onOpenUpdateDialog = {},
                    onPreviewCelebration = {},
                    onImportInstallments = {},
                    onImportBanks = {},
                    onShowMessage = {}
                )
            }
        }

        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("bk_widget_customize_button"))
        composeRule.onNodeWithText("桌面小工具（日常記帳快手）").assertIsDisplayed()
        composeRule.onNodeWithTag("bk_widget_customize_button").assertIsDisplayed()
        composeRule.onNodeWithTag("bk_widget_pin_button").assertIsDisplayed()
    }
}
