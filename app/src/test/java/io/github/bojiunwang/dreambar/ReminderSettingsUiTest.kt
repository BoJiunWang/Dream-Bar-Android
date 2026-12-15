package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.ui.screens.ToolsSettingsScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Robolectric Compose UI 驗證測試（工具箱多選提醒時機）
 * 套用模式：Compose Test Rule (`createComposeRule`) + Unidirectional Data Flow Verification
 *
 * 為什麼這樣設計（Why）：
 * 驗證工具箱中的多選提醒按鈕群組在預設「前 1 天 + 當天」狀態下能正確切換「前 3 天」，
 * 並在嘗試取消最後一項時維持至少 1 項選中且回報友善提示訊息，避免假性啟用。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class ReminderSettingsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun toolboxReminderTiming_supportsMultiSelectAndGuardsMinimumOneSelection() {
        var prefs by mutableStateOf(AppPreferences())
        val messages = mutableListOf<String>()

        composeRule.setContent {
            InstallmentLedgerTheme {
                ToolsSettingsScreen(
                    uiState = LedgerUiState(),
                    preferences = prefs,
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
                    onGlobalReminderToggle = { enabled ->
                        prefs = prefs.copy(globalReminderEnabled = enabled)
                    },
                    onReminderLeadDaysChange = { days ->
                        prefs = prefs.copy(reminderLeadDays = days)
                    },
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
                    onShowMessage = { messages += it }
                )
            }
        }

        // 預設 1A：前 3 天未選、前 1 天與當天已選（捲動 LazyColumn 至提醒設定群組）
        composeRule.onNodeWithTag("tools_settings_list").performScrollToNode(hasTestTag("reminder_lead_3d"))
        composeRule.onNodeWithTag("reminder_lead_3d").assertIsDisplayed().assertIsOff()
        composeRule.onNodeWithTag("reminder_lead_1d").assertIsOn()
        composeRule.onNodeWithTag("reminder_lead_0d").assertIsOn()

        // 勾選前 3 天 -> 三者全選
        composeRule.onNodeWithTag("reminder_lead_3d").performClick()
        composeRule.onNodeWithTag("reminder_lead_3d").assertIsOn()
        assertEquals(
            setOf(
                ReminderLeadDay.THREE_DAYS_BEFORE,
                ReminderLeadDay.ONE_DAY_BEFORE,
                ReminderLeadDay.ON_DUE_DAY
            ),
            prefs.reminderLeadDays
        )

        // 取消前 1 天與當天 -> 僅剩前 3 天
        composeRule.onNodeWithTag("reminder_lead_1d").performClick()
        composeRule.onNodeWithTag("reminder_lead_0d").performClick()
        assertEquals(setOf(ReminderLeadDay.THREE_DAYS_BEFORE), prefs.reminderLeadDays)

        // 嘗試取消最後一項前 3 天 -> 應維持選中並透過 onShowMessage 提示
        composeRule.onNodeWithTag("reminder_lead_3d").performClick()
        composeRule.onNodeWithTag("reminder_lead_3d").assertIsOn()
        assertEquals(setOf(ReminderLeadDay.THREE_DAYS_BEFORE), prefs.reminderLeadDays)
        assertTrue(messages.isNotEmpty())
    }
}
