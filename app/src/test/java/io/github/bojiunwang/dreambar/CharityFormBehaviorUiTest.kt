package io.github.bojiunwang.dreambar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.ui.components.CharityDonationFormDialog
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Robolectric Compose UI 愛心捐款表單互動回歸測試
 * 套用模式：Compose Test Rule (`createComposeRule`) + 表單狀態與輸出驗證
 *
 * 為什麼這樣設計（Why）：
 * 以真實 Compose 互動流程鎖定愛心捐款表單兩項核心行為：
 * 1. 選擇「信用卡扣款」並指定已設定繳款日的銀行時，每期扣款日會即時同步、顯示連動提示並以銀行扣款日儲存；
 *    切換為「銀行轉帳」後則解除鎖定恢復手動設定。
 * 2. 選擇「自訂月份」週期時，展開 12 個月複選格，勾選 1、8、12 月後即時更新摘要並正確寫入 `customMonths`，
 *    且試圖取消最後一個月份時會阻擋並顯示至少保留 1 個月的提示。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class CharityFormBehaviorUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun creditCardWithConfiguredBank_syncsAndSavesBankPaymentDueDay() {
        var savedDonation: CharityDonation? = null
        val banks = listOf(
            BankSetting(
                id = "b_esun",
                bankName = "玉山銀行",
                statementClosingDay = 10,
                paymentDueDay = 25
            )
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
                CharityDonationFormDialog(
                    initialDonation = null,
                    initialKind = CharityDonationKind.RECURRING,
                    existingBanks = listOf("玉山銀行"),
                    bankSettings = banks,
                    onDismiss = {},
                    onSave = { donation, _ -> savedDonation = donation }
                )
            }
        }

        // 輸入受贈單位
        composeRule.onNodeWithTag("charity_form_org_input")
            .performScrollTo()
            .performTextInput("家扶基金會")

        // 預設付款方式為信用卡扣款，先捲動外層表單讓銀行快選列進入可視區域，再點擊玉山銀行晶片
        composeRule.onNodeWithTag("charity_form_notes_input")
            .performScrollTo()
        composeRule.onNodeWithTag("charity_form_bank_chip_玉山銀行")
            .performClick()

        composeRule.onNodeWithTag("charity_form_bank_due_day_hint")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("charity_form_deduction_day_input")
            .performScrollTo()
            .assertTextContains("25", substring = true)

        // 切換為銀行轉帳後應解除連動提示
        composeRule.onNodeWithTag("charity_method_bank_transfer")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("charity_form_bank_due_day_hint").assertDoesNotExist()

        // 切回信用卡扣款後再次鎖定為 25 號並儲存
        composeRule.onNodeWithTag("charity_method_credit_card")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("charity_form_bank_due_day_hint")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("charity_form_save_btn").performClick()

        val result = savedDonation
        assertNotNull(result)
        assertEquals(CharityPaymentMethod.CREDIT_CARD, result!!.paymentMethod)
        assertEquals("玉山銀行", result.bankName)
        assertEquals(25, result.deductionDay)
    }

    @Test
    fun customMonthsPicker_selectsJanAugDec_andPreventsEmptySelection() {
        var savedDonation: CharityDonation? = null
        // 以既有一筆起始日 2026-01-15 的紀錄開啟編輯，預設僅選 1 月，方便穩定驗證 1、8、12 月複選
        val initial = CharityDonation(
            id = "c_edit_custom",
            organizationName = "世界展望會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 1000L,
            startDate = "2026-01-15",
            deductionDay = 15
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
                CharityDonationFormDialog(
                    initialDonation = initial,
                    existingBanks = emptyList(),
                    bankSettings = emptyList(),
                    onDismiss = {},
                    onSave = { donation, _ -> savedDonation = donation }
                )
            }
        }

        // 切換為「自訂月份」週期
        composeRule.onNodeWithTag("charity_freq_custom_months")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("charity_custom_months_panel")
            .performScrollTo()
            .assertIsDisplayed()

        // 試圖取消僅存的 1 月應被攔截並顯示最少 1 個月提示
        composeRule.onNodeWithTag("charity_custom_month_1")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("charity_custom_months_min_hint")
            .performScrollTo()
            .assertIsDisplayed()

        // 加選 8 月與 12 月
        composeRule.onNodeWithTag("charity_custom_month_8")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("charity_custom_month_12")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("charity_custom_months_summary")
            .performScrollTo()
            .assertTextContains("1、8、12 月", substring = true)

        composeRule.onNodeWithTag("charity_form_save_btn").performClick()

        val result = savedDonation
        assertNotNull(result)
        assertEquals(CharityDonationFrequency.CUSTOM_MONTHS, result!!.frequency)
        assertEquals(listOf(1, 8, 12), result.normalizedCustomMonths)
    }
}
