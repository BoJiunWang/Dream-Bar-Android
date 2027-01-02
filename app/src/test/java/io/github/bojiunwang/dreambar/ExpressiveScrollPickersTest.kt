package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.ui.components.ExpressiveDayOfMonthField
import io.github.bojiunwang.dreambar.ui.components.ExpressiveYearMonthScrollPickerContent
import io.github.bojiunwang.dreambar.ui.screens.ToolsSettingsScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Robolectric Compose UI 測試（M3 Expressive ScrollField 滾輪選擇器）
 * 套用模式：Compose Test Rule (`createComposeRule`) + State Hoisting Verification
 *
 * 為什麼這樣設計（Why）：
 * 驗證 `ScrollField`（Material 3 `1.6.0-alpha03`）封裝之共用時間雙輪與每月日期單輪元件：
 * 1. 工具箱點擊提醒時間列可展開雙輪 Dialog、透過常用快選捲動並儲存更新 `HH:mm`。
 * 2. `ExpressiveDayOfMonthField` 支援 `assertTextContains` 與點擊開窗選取日期；鎖定狀態不開窗。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w411dp-h915dp-xxhdpi")
class ExpressiveScrollPickersTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun toolboxReminderTime_opensScrollFieldDialogAndUpdatesPreference() {
        var prefs by mutableStateOf(AppPreferences(reminderHour = 9, reminderMinute = 0))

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
                    onGlobalReminderToggle = {},
                    onReminderLeadDaysChange = {},
                    onReminderTimeChange = { h, m ->
                        prefs = prefs.copy(reminderHour = h, reminderMinute = m)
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
                    onShowMessage = {}
                )
            }
        }

        composeRule.onNodeWithTag("tools_settings_list")
            .performScrollToNode(hasTestTag("reminder_time_picker_row"))
        composeRule.onNodeWithTag("reminder_time_value_text", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("09:00")

        composeRule.onNodeWithTag("reminder_time_picker_row").performClick()
        composeRule.onNodeWithTag("time_picker_preview_text")
            .assertIsDisplayed()
            .assertTextContains("09:00")

        composeRule.onNodeWithTag("time_preset_20_0")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("time_picker_preview_text")
            .assertTextContains("20:00")
        composeRule.onNodeWithTag("time_picker_confirm_btn")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("time_picker_preview_text").assertDoesNotExist()
        assertEquals(20, prefs.reminderHour)
        assertEquals(0, prefs.reminderMinute)
        composeRule.onNodeWithTag("reminder_time_value_text", useUnmergedTree = true)
            .assertTextContains("20:00")
    }

    @Test
    fun dayOfMonthField_opensWheelAndUpdatesDay_andLockedStateIgnoresClicks() {
        var selectedDay by mutableIntStateOf(15)
        var locked by mutableStateOf(false)

        composeRule.setContent {
            InstallmentLedgerTheme {
                ExpressiveDayOfMonthField(
                    day = selectedDay,
                    onDaySelected = { selectedDay = it },
                    label = "扣款日",
                    locked = locked,
                    fieldTestTag = "test_day_field"
                )
            }
        }

        composeRule.onNodeWithTag("test_day_field")
            .assertIsDisplayed()
            .assertTextContains("15", substring = true)
            .performClick()

        composeRule.onNodeWithTag("day_picker_preview_text")
            .assertIsDisplayed()
            .assertTextContains("15", substring = true)

        composeRule.onNodeWithTag("day_preset_20")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("day_picker_preview_text")
            .assertTextContains("20", substring = true)
        composeRule.onNodeWithTag("day_picker_confirm_btn")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("day_picker_preview_text").assertDoesNotExist()
        assertEquals(20, selectedDay)
        composeRule.onNodeWithTag("test_day_field").assertTextContains("20", substring = true)

        // 切換為鎖定狀態後點擊不可開啟滾輪對話框
        composeRule.runOnIdle { locked = true }
        composeRule.onNodeWithTag("test_day_field").performClick()
        composeRule.onNodeWithTag("day_picker_preview_text").assertDoesNotExist()
    }

    @Test
    fun yearMonthScrollPickerContent_clampsInitialOutOfBoundsAndConfirms() {
        var confirmed: YearMonth? = null
        composeRule.setContent {
            InstallmentLedgerTheme {
                ExpressiveYearMonthScrollPickerContent(
                    initialYearMonth = YearMonth.of(2027, 5),
                    minYearMonth = YearMonth.of(2025, 6),
                    maxYearMonth = YearMonth.of(2026, 12),
                    onDismiss = {},
                    onConfirm = { confirmed = it }
                )
            }
        }
        composeRule.onNodeWithTag("year_month_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("year_month_picker_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("year_month_picker_confirm_btn").performClick()
        assertEquals(YearMonth.of(2026, 12), confirmed)
    }
}
