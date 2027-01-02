package io.github.bojiunwang.dreambar

import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSnapshot
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.ui.components.StatementImportRulesSheetContent
import io.github.bojiunwang.dreambar.ui.screens.ToolsSettingsScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 工具箱設定分組、M3 原生選取語意與正向統一口徑文案驗證（ToolsSettingsGroupingAndCopyTest）
 * 套用模式：Robolectric Compose UI Verification + String Resource Consistency Audit
 *
 * 為什麼這樣設計（Why）：
 * 驗證工具箱依「帳務設定 → 提醒與行事曆 → AI 功能 → 個人化 → 帳號與資料 → 小工具與系統」6 大優先群組分類、
 * AI 區依功能拆分為 3 張獨立卡片、兩張桌面小工具整合至小工具與系統區上方、
 * 原生 FilterChip 選取狀態正確更新，以及 App 與小工具文案維持正向統一。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class ToolsSettingsGroupingAndCopyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun categoryFiltersUseNativeSelectionAndIsolateSixPriorityGroups() {
        composeRule.setContent {
            InstallmentLedgerTheme {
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

        // 預設選取 ALL；驗證 6 個分類 FilterChip 依新順序（帳務 → 提醒 → AI → 個人化 → 帳號資料 → 小工具與系統）具備原生 selected 語意
        composeRule.onNodeWithTag("toolbox_cat_all").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("toolbox_cat_ledger").assertIsNotSelected()
        composeRule.onNodeWithTag("toolbox_cat_reminders").assertIsNotSelected()
        composeRule.onNodeWithTag("toolbox_cat_ai_sprite").performScrollTo().assertIsNotSelected()
        composeRule.onNodeWithTag("toolbox_cat_personalization").performScrollTo().assertIsNotSelected()
        composeRule.onNodeWithTag("toolbox_cat_data_system").performScrollTo().assertIsNotSelected()
        composeRule.onNodeWithTag("toolbox_cat_system").performScrollTo().assertIsNotSelected()

        // 驗證頂部篩選列「AI 功能」確實排在「個人化」之前
        val aiChipLeft = composeRule.onNodeWithTag("toolbox_cat_ai_sprite")
            .performScrollTo()
            .fetchSemanticsNode().boundsInRoot.left
        val personalizationChipLeft = composeRule.onNodeWithTag("toolbox_cat_personalization")
            .performScrollTo()
            .fetchSemanticsNode().boundsInRoot.left
        assertTrue("AI 功能分類應排在個人化之前", aiChipLeft < personalizationChipLeft)

        // 切換至「帳號與資料」群組：不應再夾帶 App 系統更新或桌面小工具卡片
        composeRule.onNodeWithTag("toolbox_cat_data_system").performScrollTo().performClick()
        composeRule.onNodeWithTag("toolbox_cat_data_system").assertIsSelected()
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("settings_auth_badge"))
        composeRule.onNodeWithTag("settings_auth_badge").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("check_update_btn").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("widget_customize_button").fetchSemanticsNodes().isEmpty())

        // 切換至「小工具與系統」群組：兩張桌面小工具排在上方、版本與系統更新卡片排在下方
        composeRule.onNodeWithTag("toolbox_cat_system").performScrollTo().performClick()
        composeRule.onNodeWithTag("toolbox_cat_system").assertIsSelected()
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("tools_home_widget_card"))
        composeRule.onNodeWithTag("widget_customize_button").assertIsDisplayed()
        val homeWidgetTop = composeRule.onNodeWithTag("tools_home_widget_card").fetchSemanticsNode().boundsInRoot.top
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("tools_bookkeeping_widget_card"))
        composeRule.onNodeWithTag("bk_widget_customize_button").assertIsDisplayed()
        val bookkeepingWidgetTop = composeRule.onNodeWithTag("tools_bookkeeping_widget_card").fetchSemanticsNode().boundsInRoot.top
        assertTrue("夢想桌面小工具應位於記帳桌面小工具上方", homeWidgetTop < bookkeepingWidgetTop)
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("tools_app_update_card"))
        composeRule.onNodeWithTag("check_update_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("auto_check_updates_switch", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("v${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("settings_auth_badge").fetchSemanticsNodes().isEmpty())

        // 切換至「AI 功能」群組：確認已依功能拆分為 3 張獨立卡片（小精靈與學習／帳單規則／雲端引擎）
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("toolbox_cat_all"))
        composeRule.onNodeWithTag("toolbox_cat_ai_sprite").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_dream_sprite_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dream_sprite_toggle_switch", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("sprite_style_${SpriteVoiceStyle.WARM_HUMOR.name.lowercase()}"))
        composeRule.onNodeWithTag("sprite_style_${SpriteVoiceStyle.WARM_HUMOR.name.lowercase()}")
            .assertIsSelected()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("tools_manage_ai_learning_btn"))
        composeRule.onNodeWithTag("tools_manage_ai_learning_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("tools_statement_rules_card"))
        composeRule.onNodeWithTag("tools_manage_statement_rules_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("tools_ai_model_config_card"))
        composeRule.onNodeWithTag("ai_model_config_sync_btn").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("tools_sprite_manage_income_btn").fetchSemanticsNodes().isEmpty())

        // 切換至「個人化」群組：確認僅含主題、語言、字體與動畫，不再夾帶桌面小工具卡片
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("toolbox_cat_all"))
        composeRule.onNodeWithTag("toolbox_cat_personalization").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("theme_system"))
        composeRule.onNodeWithTag("theme_system").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("lang_zh_tw_chip"))
        composeRule.onNodeWithTag("lang_zh_tw_chip").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("tools_home_widget_card").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("tools_bookkeeping_widget_card").fetchSemanticsNodes().isEmpty())

        // 切換至「提醒與行事曆」群組（先捲回頂部分類列再切換）
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("toolbox_cat_all"))
        composeRule.onNodeWithTag("toolbox_cat_reminders").performScrollTo().performClick()
        composeRule.onNodeWithTag("global_reminder_switch", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("reminder_lead_3d"))
        composeRule.onNodeWithTag("reminder_lead_3d").assertIsDisplayed()
    }

    @Test
    fun versionAndPositiveDreamBarStringsStayUnified() {
        assertEquals("1.2.0", BuildConfig.VERSION_NAME)
        assertEquals(24, BuildConfig.VERSION_CODE)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val enConfig = android.content.res.Configuration(context.resources.configuration).apply {
            setLocale(java.util.Locale.ENGLISH)
        }
        val enCtx = context.createConfigurationContext(enConfig)
        // 驗證英文慶祝副標中的 100%% 已正確跳脫，避免 String.format 拋出 UnknownFormatConversionException
        val singleSub = enCtx.getString(R.string.celebrate_single_sub, "MacBook", 3, 12)
        val paidOffSub = enCtx.getString(R.string.celebrate_paidoff_sub, "MacBook", "59,900")
        assertTrue(singleSub.contains("100%"))
        assertTrue(paidOffSub.contains("100%"))
        val activeCountText = context.getString(R.string.kpi_active_count, 3, 2)
        val remainingDebtLabel = context.getString(R.string.kpi_remaining_debt)
        val toolboxGroupLedger = context.getString(R.string.toolbox_group_ledger)
        val toolboxGroupReminders = context.getString(R.string.toolbox_group_reminders)
        val toolboxGroupSystem = context.getString(R.string.toolbox_group_system)
        val prepayAmountLabel = context.getString(R.string.mortgage_prepay_amount)
        val charityDueSynced = context.getString(R.string.charity_form_bank_due_day_synced, "玉山銀行", 25)
        val reminderLeadToday = context.getString(R.string.reminder_dialog_lead_today)

        assertFalse("進度摘要應避免負面「尚欠」字眼", activeCountText.contains("尚欠"))
        assertTrue(activeCountText.contains("集氣中"))
        assertTrue(activeCountText.contains("已圓夢"))
        assertEquals("待解鎖金額", remainingDebtLabel)
        assertFalse("築巢提前還本不應殘留「清償」字眼", prepayAmountLabel.contains("清償"))
        assertTrue("愛心銀行扣款日應統一使用「日」而非「號」", charityDueSynced.contains("25 日"))
        assertEquals("今日圓夢扣款", reminderLeadToday)
        assertTrue(toolboxGroupLedger.isNotBlank())
        assertTrue(toolboxGroupReminders.isNotBlank())
        assertTrue(toolboxGroupSystem.isNotBlank())
    }

    /**
     * 鎖定小精靈中英文名稱與相關提示文案統一為「圓夢小精靈／Dream Sprite」，
     * 避免日後新增字串時再度混用「城堡小精靈／Castle Sprite」。
     */
    @Test
    fun spriteNamingStaysUnifiedInZhAndEn() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val zhSpriteStrings = listOf(
            baseContext.getString(R.string.sprite_name),
            baseContext.getString(R.string.sprite_fab_cd),
            baseContext.getString(R.string.sprite_thinking_hint),
            baseContext.getString(R.string.sprite_settings_title),
            baseContext.getString(R.string.sprite_settings_toggle),
            baseContext.getString(R.string.widget_sprite_playground_cd)
        )
        zhSpriteStrings.forEach { text ->
            assertFalse("中文小精靈文案不應殘留「城堡小精靈」：$text", text.contains("城堡小精靈"))
            assertTrue("中文小精靈文案應統一使用「圓夢小精靈」：$text", text.contains("圓夢小精靈"))
        }

        // 切換 Configuration locale 至英文，驗證 values-en/strings.xml 同步統一為 Dream Sprite
        val enConfig = Configuration(baseContext.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        val enContext = baseContext.createConfigurationContext(enConfig)
        val enSpriteStrings = listOf(
            enContext.getString(R.string.sprite_name),
            enContext.getString(R.string.sprite_fab_cd),
            enContext.getString(R.string.sprite_thinking_hint),
            enContext.getString(R.string.sprite_settings_title),
            enContext.getString(R.string.sprite_settings_toggle),
            enContext.getString(R.string.widget_sprite_playground_cd)
        )
        enSpriteStrings.forEach { text ->
            assertFalse("英文小精靈文案不應殘留 Castle Sprite：$text", text.contains("Castle Sprite", ignoreCase = true))
            assertFalse("英文小精靈文案不應殘留 castle Dream Sprite：$text", text.contains("castle Dream Sprite", ignoreCase = true))
            assertTrue("英文小精靈文案應統一使用 Dream Sprite：$text", text.contains("Dream Sprite"))
        }

        // 驗證新分組雙語名稱（AI 涵蓋三張功能卡、小工具與系統合併、個人化不再含小工具）
        assertEquals("AI 功能", baseContext.getString(R.string.toolbox_cat_ai))
        assertEquals("AI Features", enContext.getString(R.string.toolbox_cat_ai))
        assertEquals("AI 智慧功能", baseContext.getString(R.string.toolbox_group_ai))
        assertEquals("AI Smart Features", enContext.getString(R.string.toolbox_group_ai))
        assertEquals("小工具與系統", baseContext.getString(R.string.toolbox_cat_system))
        assertEquals("Widgets & System", enContext.getString(R.string.toolbox_cat_system))
        assertTrue(baseContext.getString(R.string.toolbox_group_system).contains("小工具"))
        assertTrue(enContext.getString(R.string.toolbox_group_system).contains("Widgets"))
        assertFalse(baseContext.getString(R.string.toolbox_group_personalization).contains("小工具"))
        assertFalse(enContext.getString(R.string.toolbox_group_personalization).contains("Widget", ignoreCase = true))
        assertTrue(baseContext.getString(R.string.toolbox_group_personalization).contains("動畫"))
        assertFalse(baseContext.getString(R.string.toolbox_group_personalization).contains("動效"))
        assertTrue(enContext.getString(R.string.toolbox_group_personalization).contains("Animations"))
    }

    @Test
    fun aiModelConfigSectionShowsRemoteStateAndTriggersManualSync() {
        var syncClickedCount = 0
        val remoteSnapshot = AiModelConfigSnapshot(
            config = AiModelConfig.DEFAULT,
            source = AiModelConfigSource.REMOTE,
            lastFetchStatus = AiModelFetchStatus.SUCCESS,
            lastFetchTimeMillis = 1_766_391_600_000L,
            isRefreshing = false
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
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
                    onShowMessage = {},
                    aiModelConfigSnapshot = remoteSnapshot,
                    onSyncAiModelConfigClick = { syncClickedCount++ }
                )
            }
        }

        composeRule.onNodeWithTag("toolbox_cat_ai_sprite").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("ai_model_config_sync_btn"))
        composeRule.onNodeWithTag("ai_model_config_source_badge").assertIsDisplayed()
        composeRule.onNodeWithText("已連上雲端最新模板").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_config_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_config_quota_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_config_fetch_meta").assertIsDisplayed()
        // 確認舊版 GitHub Prompt 同步控制項已完全移除，統一改由 Firebase Server Prompt Templates 託管
        assertTrue(composeRule.onAllNodesWithTag("sprite_prompt_sync_btn").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("sprite_prompt_auto_update_switch").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("ai_model_config_sync_btn").assertIsEnabled().performClick()
        assertEquals(1, syncClickedCount)
    }

    @Test
    fun aiModelConfigSectionShowsQuotaOverrideAndMaintenanceBadgesWhenPaused() {
        val pausedSnapshot = AiModelConfigSnapshot(
            config = AiModelConfig.DEFAULT.copy(
                spriteMaxDailyWhispers = 15,
                spriteAiEnabled = false,
                statementParserAiEnabled = false
            ),
            source = AiModelConfigSource.REMOTE,
            lastFetchStatus = AiModelFetchStatus.SUCCESS,
            lastFetchTimeMillis = 1_766_391_600_000L,
            isRefreshing = false
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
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
                    onShowMessage = {},
                    aiModelConfigSnapshot = pausedSnapshot
                )
            }
        }

        composeRule.onNodeWithTag("toolbox_cat_ai_sprite").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("ai_model_config_sync_btn"))
        composeRule.onNodeWithTag("ai_model_config_sprite_paused_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_config_statement_paused_badge").assertIsDisplayed()
        composeRule.onNodeWithText("小精靈每日對話額度（分析與追問共用）：15 次").assertIsDisplayed()
    }

    @Test
    fun aiModelConfigSectionShowsDefaultStateAndDisablesButtonWhileRefreshing() {
        val refreshingDefaultSnapshot = AiModelConfigSnapshot(
            config = AiModelConfig.DEFAULT,
            source = AiModelConfigSource.BUNDLED_DEFAULT,
            lastFetchStatus = AiModelFetchStatus.NO_FETCH_YET,
            lastFetchTimeMillis = 0L,
            isRefreshing = true
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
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
                    onShowMessage = {},
                    aiModelConfigSnapshot = refreshingDefaultSnapshot
                )
            }
        }

        composeRule.onNodeWithTag("toolbox_cat_ai_sprite").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("ai_model_config_sync_btn"))
        composeRule.onNodeWithText("使用預設模板路由").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_config_sync_btn").assertIsNotEnabled()
    }

    @Test
    fun aiModelConfigStringsExistInBothZhAndEn() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val enConfig = Configuration(baseContext.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        val enContext = baseContext.createConfigurationContext(enConfig)

        val zhNegativeWords = listOf("失敗", "上限", "未連接", "逾時")
        val enNegativeWords = listOf("failed", "offline", "rate limit")
        val allConfigKeys = listOf(
            R.string.ai_model_config_section_title,
            R.string.ai_model_config_card_desc,
            R.string.ai_model_config_source_remote,
            R.string.ai_model_config_source_default,
            R.string.ai_model_config_source_uninitialized,
            R.string.ai_model_config_status_failure,
            R.string.ai_model_config_sync_btn,
            R.string.ai_model_config_sync_throttled_toast,
            R.string.ai_model_config_sync_unavailable_toast,
            R.string.ai_model_config_sprite_paused_badge,
            R.string.ai_model_config_statement_paused_badge,
            R.string.statement_err_ai_paused
        )
        allConfigKeys.forEach { resId ->
            val zhText = baseContext.getString(resId)
            val enText = enContext.getString(resId)
            assertTrue(zhText.isNotBlank())
            assertTrue(enText.isNotBlank())
            zhNegativeWords.forEach { word ->
                assertFalse("中文 AI 設定文案應避免冷硬字眼「$word」：$zhText", zhText.contains(word))
            }
            enNegativeWords.forEach { word ->
                assertFalse("英文 AI 設定文案應避免冷硬字眼「$word」：$enText", enText.contains(word, ignoreCase = true))
            }
        }
        val zhFormattedSamples = listOf(
            baseContext.getString(
                R.string.ai_model_config_active_summary,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID
            ),
            baseContext.getString(R.string.ai_model_config_last_sync_time, "12/22 16:20", 25),
            baseContext.getString(R.string.ai_model_config_status_not_fetched, 25),
            baseContext.getString(R.string.ai_model_config_status_throttled, 25),
            baseContext.getString(R.string.ai_model_config_status_unavailable, 25),
            baseContext.getString(
                R.string.ai_model_config_sync_updated_toast,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            baseContext.getString(
                R.string.ai_model_config_sync_remote_uptodate_toast,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            baseContext.getString(
                R.string.ai_model_config_sync_default_toast,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            baseContext.getString(R.string.ai_model_config_sync_error_toast, "network"),
            baseContext.getString(R.string.ai_model_config_quota_summary, 10),
            baseContext.getString(
                R.string.ai_model_config_followup_summary,
                AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID
            )
        )
        val enFormattedSamples = listOf(
            enContext.getString(
                R.string.ai_model_config_active_summary,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID
            ),
            enContext.getString(R.string.ai_model_config_last_sync_time, "12/22 16:20", 25),
            enContext.getString(R.string.ai_model_config_status_not_fetched, 25),
            enContext.getString(R.string.ai_model_config_status_throttled, 25),
            enContext.getString(R.string.ai_model_config_status_unavailable, 25),
            enContext.getString(
                R.string.ai_model_config_sync_updated_toast,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            enContext.getString(
                R.string.ai_model_config_sync_remote_uptodate_toast,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            enContext.getString(
                R.string.ai_model_config_sync_default_toast,
                AiModelConfig.DEFAULT_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            enContext.getString(R.string.ai_model_config_sync_error_toast, "network"),
            enContext.getString(R.string.ai_model_config_quota_summary, 10),
            enContext.getString(
                R.string.ai_model_config_followup_summary,
                AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID
            )
        )
        zhFormattedSamples.forEach { text ->
            zhNegativeWords.forEach { word ->
                assertFalse("中文 AI 設定文案應避免冷硬字眼「$word」：$text", text.contains(word))
            }
        }
        enFormattedSamples.forEach { text ->
            enNegativeWords.forEach { word ->
                assertFalse("英文 AI 設定文案應避免冷硬字眼「$word」：$text", text.contains(word, ignoreCase = true))
            }
        }
        assertTrue(zhFormattedSamples[0].contains("小精靈：dream-sprite-scoped-v2\n備援：dream-sprite-scoped-fallback-v2"))
        assertTrue(zhFormattedSamples[0].contains("\n帳單解析：statement-parser-v1\n備援：statement-parser-fallback-v1"))
        assertTrue(zhFormattedSamples[10].contains("追問對話：dream-sprite-followup-v1\n備援：dream-sprite-followup-fallback-v1"))
        assertTrue(enFormattedSamples[0].contains("Sprite: dream-sprite-scoped-v2\nBackup: dream-sprite-scoped-fallback-v2"))
        assertTrue(enFormattedSamples[0].contains("\nStatement: statement-parser-v1\nBackup: statement-parser-fallback-v1"))
        assertTrue(enFormattedSamples[10].contains("Follow-up: dream-sprite-followup-v1\nBackup: dream-sprite-followup-fallback-v1"))
        assertTrue(zhFormattedSamples[1].contains("25"))
        assertTrue(enFormattedSamples[1].contains("25s"))
        assertTrue(baseContext.getString(R.string.statement_err_ai_template_not_found).contains("Firebase Console"))
        assertTrue(enContext.getString(R.string.statement_err_ai_template_not_found).contains("Firebase Console"))
    }

    @Test
    fun signedInAccountCardDefaultsToLocalOnlyAndAllowsOptInDualCloudSync() {
        var ledgerSyncToggledTo: Boolean? = null
        var rulesSyncToggledTo: Boolean? = null
        var syncNowClicks = 0

        composeRule.setContent {
            var prefs by remember { mutableStateOf(AppPreferences()) }
            InstallmentLedgerTheme {
                ToolsSettingsScreen(
                    uiState = LedgerUiState(),
                    preferences = prefs,
                    userEmail = "tester@example.com",
                    userName = "Dream Tester",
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
                    onToggleCloudSync = { enabled ->
                        ledgerSyncToggledTo = enabled
                        prefs = prefs.copy(cloudSyncEnabled = enabled)
                    },
                    onToggleStatementRulesCloudSync = { enabled ->
                        rulesSyncToggledTo = enabled
                        prefs = prefs.copy(statementRulesCloudSyncEnabled = enabled)
                    },
                    onSyncNowToCloud = { syncNowClicks++ },
                    onShowMessage = {}
                )
            }
        }

        composeRule.onNodeWithTag("toolbox_cat_data_system").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("settings_cloud_sync_switch"))

        // 預設登入後兩組同步開關皆關閉，狀態徽章顯示「本機安心保存」，且不顯示立即同步按鈕
        composeRule.onNodeWithText("本機安心保存").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("settings_sync_now_btn").fetchSemanticsNodes().isEmpty())

        // 開啟「主帳本雲端同步」後，狀態切換為「雲端已同步」並顯示立即同步按鈕
        composeRule.onNodeWithTag("settings_cloud_sync_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(true, ledgerSyncToggledTo)
        composeRule.onNodeWithText("雲端已同步").assertIsDisplayed()

        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("settings_statement_rules_cloud_sync_switch"))
        composeRule.onNodeWithTag("settings_statement_rules_cloud_sync_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(true, rulesSyncToggledTo)

        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("settings_sync_now_btn"))
        composeRule.onNodeWithTag("settings_sync_now_btn").assertIsEnabled().performClick()
        assertEquals(1, syncNowClicks)
    }

    @Test
    fun statementRulesSheetSupportsSearchFilterDeleteAndTwoStepClearAll() {
        val deletedIds = mutableListOf<String>()
        var clearedAll = false

        composeRule.setContent {
            var rules by remember {
                mutableStateOf(
                    listOf(
                        StatementImportRule(
                            id = "r1",
                            merchantKey = "pchome",
                            sampleMerchantName = "PChome 線上購物",
                            bankKey = "cathay",
                            targetDestination = StatementTargetDestination.INSTALLMENT,
                            preferredDecision = StatementItemDecision.UPDATE_EXISTING,
                            customTitle = "MacBook Air M4",
                            installmentCategory = InstallmentCategory.ELECTRONICS.name,
                            signatureTotalPeriods = 12,
                            hitCount = 3
                        ),
                        StatementImportRule(
                            id = "r2",
                            merchantKey = "netflix",
                            sampleMerchantName = "NETFLIX.COM",
                            bankKey = "esun",
                            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
                            preferredDecision = StatementItemDecision.ADD_NEW,
                            customTitle = "Netflix 家庭方案",
                            dailyCategory = DailyExpenseCategory.ENTERTAINMENT.name,
                            tags = listOf("訂閱"),
                            hitCount = 4
                        )
                    )
                )
            }
            InstallmentLedgerTheme {
                StatementImportRulesSheetContent(
                    rules = rules,
                    isSignedIn = true,
                    rulesCloudSyncEnabled = false,
                    isEnglish = false,
                    onToggleRulesCloudSync = {},
                    onDeleteRule = { id ->
                        deletedIds += id
                        rules = rules.filterNot { it.id == id }
                    },
                    onClearAllRules = {
                        clearedAll = true
                        rules = emptyList()
                    },
                    onDismiss = {}
                )
            }
        }

        // 驗證搜尋過濾與單筆刪除
        composeRule.onNodeWithTag("statement_rules_search_input").performTextInput("Netflix")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statement_rule_card_r2").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("statement_rule_card_r1").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("statement_rule_delete_r2").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("r2"), deletedIds)

        // 清除搜尋後點擊「清除全部記憶規則」並二次確認
        composeRule.onNodeWithTag("statement_rules_clear_all_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statement_rules_clear_confirm_btn").performClick()
        composeRule.waitForIdle()

        assertTrue(clearedAll)
        composeRule.onNodeWithTag("statement_rules_empty_state").assertIsDisplayed()
    }
}

