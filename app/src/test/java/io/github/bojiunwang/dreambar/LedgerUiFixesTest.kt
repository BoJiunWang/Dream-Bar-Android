package io.github.bojiunwang.dreambar

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.ui.components.InstallmentFormDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageRateChangeDialog
import io.github.bojiunwang.dreambar.ui.screens.LedgerScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Robolectric Compose UI 驗證測試
 * 套用模式：Compose Test Rule (`createComposeRule`) + State Hoisting Verification
 *
 * 為什麼這樣設計（Why）：
 * 驗證 UI 層修正：
 * 1. `InstallmentFormDialog` 不再顯示「剩餘期數」與「繳款日」輸入框，並防止連點儲存產生兩筆。
 * 2. `LedgerScreen` 卡片跟隨銀行設定顯示結帳／繳款日，且點擊卡片可展開完整多行註解。
 * 3. `MortgageRateChangeDialog` 搭配 `TextFieldLabelPosition.Above()` 能正常呈現兩行標題不崩潰。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class LedgerUiFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun installmentForm_hidesManualRemainingAndBillingFields_andPreventsDoubleSave() {
        var saveCount = 0
        val savedIds = mutableListOf<String>()
        val banks = listOf(
            BankSetting(
                id = "b1",
                bankName = "玉山銀行",
                statementClosingDay = 15,
                paymentDueDay = 28
            )
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
                InstallmentFormDialog(
                    initialItem = null,
                    existingBanks = listOf("玉山銀行"),
                    bankSettings = banks,
                    customCategories = emptyList(),
                    isEnglish = false,
                    onDismiss = {},
                    onSave = { item, _ ->
                        saveCount++
                        savedIds += item.id
                    }
                )
            }
        }

        // 不應出現「剩餘期數」或「繳款日」輸入欄位
        composeRule.onAllNodesWithText("剩餘期數").assertCountEquals(0)
        composeRule.onAllNodesWithText("繳款日 (1–31)").assertCountEquals(0)

        composeRule.onNodeWithTag("input_item_name").performTextInput("無線耳機")
        composeRule.onNodeWithTag("input_bank_name").performTextInput("玉山銀行")
        composeRule.onNodeWithTag("input_total_amount").performTextInput("12000")

        composeRule.onNodeWithTag("bank_schedule_sync_hint").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("preview_initial_progress").performScrollTo().assertIsDisplayed()

        // 連點兩次儲存按鈕：應鎖定按鈕且僅觸發一次 onSave
        composeRule.onNodeWithTag("save_installment_button").performClick()
        composeRule.onNodeWithTag("save_installment_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("save_installment_button").performClick()

        assertEquals(1, saveCount)
        assertEquals(1, savedIds.size)
        assertTrue(savedIds.first().startsWith("inst_"))
    }

    @Test
    fun ledgerCard_displaysBankClosingAndDueDays_andExpandsNotesOnTap() {
        val multiLineNotes = "1. 主機本體\n2. 原廠保護殼\n3. 延長保固兩年\n4. 螢幕保護貼"
        val item = InstallmentItem(
            id = "inst-notes-1",
            itemName = "Switch 2",
            bankName = "國泰世華",
            totalAmount = 18_000L,
            totalPeriods = 6,
            remainingPeriods = 5,
            amountPerPeriod = 3_000L,
            billingDay = 15,
            purchaseDate = "2026-11-01",
            category = "ELECTRONICS",
            notes = multiLineNotes
        )
        val bank = BankSetting(
            id = "b-cathay",
            bankName = "國泰世華",
            statementClosingDay = 12,
            paymentDueDay = 27
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
                LedgerScreen(
                    uiState = LedgerUiState(
                        installments = listOf(item),
                        filteredInstallments = listOf(item),
                        bankSettings = listOf(bank),
                        availableBanks = listOf("國泰世華")
                    ),
                    isEnglish = false,
                    onSearchChange = {},
                    onBankFilterChange = {},
                    onStatusFilterChange = {},
                    onSortChange = {},
                    onAdjustPeriod = { _, _ -> },
                    onEditItem = {},
                    onShareItemCard = {},
                    onDeleteItem = {}
                )
            }
        }

        // 銀行設定已集中移至工具箱，夢想清單不再顯示銀行設定按鈕
        composeRule.onAllNodesWithTag("ledger_banks_button").assertCountEquals(0)
        // 卡片標籤即時顯示銀行的結帳日與繳款日
        composeRule.onNodeWithText("結帳 12 日 · 繳款 27 日").assertIsDisplayed()
        // 點擊卡片前為收合狀態（註解超出 2 行顯示展開提示），點擊後展開完整註解清單並切換為收合提示
        composeRule.onNodeWithTag("installment_notes_inst-notes-1", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("installment_card_inst-notes-1").performClick()
        composeRule.onNodeWithTag("installment_notes_inst-notes-1", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(multiLineNotes, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("收合註解", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun mortgageRateDialog_rendersTwoColumnAboveLabelsCleanly() {
        val loan = MortgageLoan(
            id = "mort-1",
            loanName = "夢想城堡",
            bankName = "玉山銀行",
            principalAmount = 10_000_000L,
            totalMonths = 360,
            startDate = "2025-01-01",
            paymentDay = 15,
            initialAnnualRate = 2.185
        )
        composeRule.setContent {
            InstallmentLedgerTheme {
                MortgageRateChangeDialog(
                    loan = loan,
                    currentPeriod = 12,
                    onDismiss = {},
                    onAddSegment = {},
                    onRemoveSegment = {}
                )
            }
        }

        composeRule.onNodeWithText("生效起始期數").assertIsDisplayed()
        composeRule.onNodeWithText("新生效年利率 (%)").assertIsDisplayed()
    }

    @Test
    fun categories_unifyPresetLabelsBetweenSettingsFormAndLedger_withLegacyAliasCompatibility() {
        // 1. 內建分類與舊版別名皆正規化為同一 Enum，並統一顯示為現行設定名稱（如「3C 逸品」）
        assertEquals(
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.ELECTRONICS,
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.findPresetOrNull("3C 逸品")
        )
        assertEquals(
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.ELECTRONICS,
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.findPresetOrNull("3C逸品")
        )
        assertEquals(
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.ELECTRONICS,
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.findPresetOrNull("3C電子")
        )
        assertEquals(
            "3C 逸品",
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.displayLabel("3C電子", isEnglish = false)
        )
        assertEquals(
            "Tech & Gear",
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.displayLabel("ELECTRONICS", isEnglish = true)
        )
        assertEquals(
            "居家電器",
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.displayLabel("家電家具", isEnglish = false)
        )
        org.junit.Assert.assertFalse(
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.isCustom("3C 逸品")
        )
        org.junit.Assert.assertFalse(
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.isCustom("3C逸品")
        )
        assertTrue(
            io.github.bojiunwang.dreambar.domain.model.InstallmentCategory.isCustom("毛小孩")
        )

        // 2. 新增夢想表單預設與快選列顯示「3C 逸品」與設定中的自訂分類，且不再出現舊稱「3C電子」
        var savedCategory: String? = null
        composeRule.setContent {
            InstallmentLedgerTheme {
                InstallmentFormDialog(
                    initialItem = null,
                    existingBanks = listOf("玉山銀行"),
                    bankSettings = emptyList(),
                    customCategories = listOf("毛小孩"),
                    isEnglish = false,
                    onDismiss = {},
                    onSave = { item, _ -> savedCategory = item.category }
                )
            }
        }

        composeRule.onAllNodesWithText("3C電子").assertCountEquals(0)
        // 先捲動外層直向表單至分類快選列下方，再檢查橫向快選晶片與預設分類值
        composeRule.onNodeWithText("夢想筆記（選填）").performScrollTo()
        composeRule.onNodeWithTag("input_category").assertIsDisplayed()
        composeRule.onNodeWithText("毛小孩").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("居家電器").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("input_item_name").performScrollTo().performTextInput("iPad Pro")
        composeRule.onNodeWithTag("input_bank_name").performScrollTo().performTextInput("玉山銀行")
        composeRule.onNodeWithTag("input_total_amount").performScrollTo().performTextInput("36000")
        composeRule.onNodeWithTag("save_installment_button").performClick()

        assertEquals("ELECTRONICS", savedCategory)
    }

    @Test
    fun ledgerCard_rendersLegacyCategoryAsUnifiedPresetLabel() {
        val legacyItem = InstallmentItem(
            id = "inst-legacy-cat",
            itemName = "AirPods Max",
            bankName = "玉山銀行",
            totalAmount = 18_000L,
            totalPeriods = 6,
            remainingPeriods = 3,
            amountPerPeriod = 3_000L,
            billingDay = 15,
            purchaseDate = "2026-10-01",
            category = "3C電子"
        )

        composeRule.setContent {
            InstallmentLedgerTheme {
                LedgerScreen(
                    uiState = LedgerUiState(
                        installments = listOf(legacyItem),
                        filteredInstallments = listOf(legacyItem),
                        availableBanks = listOf("玉山銀行")
                    ),
                    isEnglish = false,
                    onSearchChange = {},
                    onBankFilterChange = {},
                    onStatusFilterChange = {},
                    onSortChange = {},
                    onAdjustPeriod = { _, _ -> },
                    onEditItem = {},
                    onShareItemCard = {},
                    onDeleteItem = {}
                )
            }
        }

        composeRule.onAllNodesWithText("3C電子").assertCountEquals(0)
        composeRule.onNodeWithText("3C 逸品").assertIsDisplayed()
    }

    private fun assertTrue(condition: Boolean) {
        org.junit.Assert.assertTrue(condition)
    }
}
