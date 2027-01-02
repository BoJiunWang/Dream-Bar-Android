package io.github.bojiunwang.dreambar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyQuickEntryMode
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.ui.components.CharityDonationFormDialog
import io.github.bojiunwang.dreambar.ui.components.DailyQuickEntrySheet
import io.github.bojiunwang.dreambar.ui.components.InstallmentFormDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageFormDialog
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 小帳全模式備註欄與全站四大表單防誤關統一機制驗證
 * 套用模式：Robolectric Compose UI Verification
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證日常小帳在「支出／收入／轉帳」三種模式皆顯示備註輸入欄，且存檔確實寫入模型。
 * 2. 驗證小帳、夢想分期、愛心公益與築巢房貸四張表單皆統一使用共用底部工作表與防誤關守衛：
 *    - 空表單點擊關閉／取消可直接關閉，不跳出干擾視窗。
 *    - 一旦輸入資料點擊關閉／取消會彈出「還沒儲存這筆紀錄喔」確認框；點「繼續編輯」保留內容、點「放棄離開」才關閉。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class UnifiedFormSheetAndNotesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun quickEntry_showsNotesFieldAcrossExpenseIncomeTransferAndSavesExpenseNote() {
        val accounts = AccountBalanceEngine.defaultStarterAccounts(isEnglish = false)
        var savedExpense: DailyExpense? = null
        var savedIncome: IncomeRecord? = null
        var savedTransfer: AccountTransfer? = null

        composeRule.setContent {
            InstallmentLedgerTheme {
                DailyQuickEntrySheet(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2027-01-01",
                    editingExpense = null,
                    editingTransfer = null,
                    editingIncome = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = accounts.first().id,
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { exp, _, _ -> savedExpense = exp },
                    onSaveIncome = { inc, _, _ -> savedIncome = inc },
                    onSaveTransfer = { tr, _, _ -> savedTransfer = tr },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        // 支出模式應顯示備註欄並可寫入備註
        composeRule.onNodeWithTag("quick_entry_notes_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("跟同事合點下午茶")

        // 切換至收入模式與轉帳模式皆應顯示同一組備註欄
        composeRule.onNodeWithTag("quick_mode_income").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_notes_input")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("quick_mode_transfer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_notes_input")
            .performScrollTo()
            .assertIsDisplayed()

        // 切回支出模式輸入金額並儲存，確認備註成功帶入 DailyExpense
        composeRule.onNodeWithTag("quick_mode_expense").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_calc_amount_bar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calc_key_1").performClick()
        composeRule.onNodeWithTag("calc_key_5").performClick()
        composeRule.onNodeWithTag("calc_key_0").performClick()
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull("支出存檔後應產生紀錄", savedExpense)
        assertEquals(150L, savedExpense?.amount)
        assertEquals("跟同事合點下午茶", savedExpense?.notes)
        assertEquals(null, savedIncome)
        assertEquals(null, savedTransfer)
    }

    @Test
    fun quickEntry_transferModeSavesNotesIntoAccountTransfer() {
        val accounts = AccountBalanceEngine.defaultStarterAccounts(isEnglish = false)
        var savedTransfer: AccountTransfer? = null

        composeRule.setContent {
            InstallmentLedgerTheme {
                DailyQuickEntrySheet(
                    initialMode = DailyQuickEntryMode.TRANSFER,
                    initialDateIso = "2027-01-01",
                    editingExpense = null,
                    editingTransfer = null,
                    editingIncome = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = accounts.first().id,
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { _, _, _ -> },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { tr, _, _ -> savedTransfer = tr },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_notes_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("補齊信用卡扣款帳戶")
        composeRule.onNodeWithTag("quick_calc_amount_bar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calc_key_5").performClick()
        composeRule.onNodeWithTag("calc_key_0").performClick()
        composeRule.onNodeWithTag("calc_key_0").performClick()
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull("轉帳存檔後應產生紀錄", savedTransfer)
        assertEquals(500L, savedTransfer?.amount)
        assertEquals("補齊信用卡扣款帳戶", savedTransfer?.notes)
    }

    @Test
    fun quickEntry_dirtyGuardPromptsConfirmAndCleanSheetDismissesDirectly() {
        val accounts = AccountBalanceEngine.defaultStarterAccounts(isEnglish = false)
        var dismissedCount = 0

        composeRule.setContent {
            InstallmentLedgerTheme {
                DailyQuickEntrySheet(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2027-01-01",
                    editingExpense = null,
                    editingTransfer = null,
                    editingIncome = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = accounts.first().id,
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { _, _, _ -> },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = { dismissedCount += 1 }
                )
            }
        }

        composeRule.waitForIdle()
        // 空表單直接按關閉：不跳確認框並直接關閉
        composeRule.onNodeWithTag("quick_entry_close_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("空表單按關閉應直接關閉", 1, dismissedCount)
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertDoesNotExist()

        // 輸入備註後成為髒表單，按關閉必須跳出確認對話框
        composeRule.onNodeWithTag("quick_entry_notes_input")
            .performScrollTo()
            .performTextInput("待確認的測試備註")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertIsDisplayed()
        assertEquals("尚未確認放棄前不應關閉", 1, dismissedCount)

        // 點「繼續編輯」應關閉確認框並保留內容
        composeRule.onNodeWithTag("form_discard_keep_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertDoesNotExist()
        assertEquals(1, dismissedCount)

        // 再次按關閉並點「放棄離開」應實際觸發 onDismiss
        composeRule.onNodeWithTag("quick_entry_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("點放棄離開後應關閉表單", 2, dismissedCount)
    }

    @Test
    fun installmentForm_usesSharedSheetAndPromptsDiscardWhenDirty() {
        var dismissedCount = 0

        composeRule.setContent {
            InstallmentLedgerTheme {
                InstallmentFormDialog(
                    initialItem = null,
                    existingBanks = listOf("玉山銀行"),
                    bankSettings = emptyList(),
                    customCategories = emptyList(),
                    isEnglish = false,
                    onDismiss = { dismissedCount += 1 },
                    onSave = { _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("installment_form_sheet").assertIsDisplayed()

        // 空表單直接按取消／關閉不彈窗
        composeRule.onNodeWithTag("installment_form_cancel_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissedCount)

        composeRule.onNodeWithTag("installment_form_close_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(2, dismissedCount)

        // 填入品項名稱後再按關閉與取消，應彈出放棄確認窗
        composeRule.onNodeWithTag("input_item_name").performTextInput("夢想筆電")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("installment_form_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertIsDisplayed()
        assertEquals(2, dismissedCount)

        composeRule.onNodeWithTag("form_discard_keep_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertDoesNotExist()
        assertEquals(2, dismissedCount)

        composeRule.onNodeWithTag("installment_form_cancel_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertIsDisplayed()
        assertEquals(2, dismissedCount)

        composeRule.onNodeWithTag("form_discard_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(3, dismissedCount)
    }

    @Test
    fun charityForm_usesUnifiedSheetAndPromptsDiscardWhenDirty() {
        var dismissedCount = 0

        composeRule.setContent {
            InstallmentLedgerTheme {
                CharityDonationFormDialog(
                    initialDonation = null,
                    existingBanks = listOf("台新銀行"),
                    bankSettings = emptyList(),
                    onDismiss = { dismissedCount += 1 },
                    onSave = { _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("charity_form_sheet").assertIsDisplayed()

        // 空表單按關閉直接關閉
        composeRule.onNodeWithTag("charity_form_close_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissedCount)

        // 填入受贈單位後按取消應彈出放棄確認窗
        composeRule.onNodeWithTag("charity_form_org_input")
            .performScrollTo()
            .performTextInput("家扶基金會")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("charity_form_cancel_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertIsDisplayed()
        assertEquals(1, dismissedCount)

        composeRule.onNodeWithTag("form_discard_keep_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertDoesNotExist()
        assertEquals(1, dismissedCount)

        composeRule.onNodeWithTag("charity_form_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(2, dismissedCount)
    }

    @Test
    fun mortgageForm_usesUnifiedSheetAndPromptsDiscardWhenDirty() {
        var dismissedCount = 0

        composeRule.setContent {
            InstallmentLedgerTheme {
                MortgageFormDialog(
                    initialLoan = null,
                    existingBanks = listOf("臺灣銀行"),
                    onDismiss = { dismissedCount += 1 },
                    onSave = { _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mortgage_form_sheet").assertIsDisplayed()

        // 空表單按取消直接關閉
        composeRule.onNodeWithTag("mortgage_form_cancel_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissedCount)

        // 輸入貸款名稱後按關閉應彈出放棄確認窗
        composeRule.onNodeWithTag("mortgage_name_input").performTextInput("築巢新家")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mortgage_form_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("form_discard_confirm_dialog").assertIsDisplayed()
        assertFalse("確認對話框存在時不應提前觸發第二次關閉", dismissedCount > 1)

        composeRule.onNodeWithTag("form_discard_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertTrue("點放棄離開後應關閉房貸表單", dismissedCount == 2)
    }
}
