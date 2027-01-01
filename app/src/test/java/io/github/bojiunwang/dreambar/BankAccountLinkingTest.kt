package io.github.bojiunwang.dreambar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickEntryMode
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAccountBindingMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.BankSettingsDialog
import io.github.bojiunwang.dreambar.ui.components.BookkeepingAccountFormContent
import io.github.bojiunwang.dreambar.ui.components.DailyQuickEntryContent
import io.github.bojiunwang.dreambar.ui.components.InstallmentFormDialog
import io.github.bojiunwang.dreambar.ui.components.StatementImportSheet
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 銀行週期排除、1 銀行多帳戶關聯與雙向帳單綁定整合測試
 * 套用模式：Unit Test + Robolectric Compose UI Test
 *
 * 為什麼這樣設計（Why）：
 * 驗證五大核心情境不會回歸：
 * 1. 刪除銀行後不再重新冒出於「尚待設定結帳日」清單，且別名銀行自動去重；
 * 2. 1 家銀行可同時關聯多張信用卡、行動支付與活存帳戶；
 * 3. 銀行設定彈窗點選整列或別名快選晶片皆即時帶入既有結帳／繳款日，並提供一鍵新增帳戶入口；
 * 4. 單筆分期、記一筆（刷卡／行動支付／活存）與帳戶表單皆完整支援銀行設定，且記一筆移除上方歷史重複列；
 * 5. AI PDF 帳單「銀行信用卡關聯」只列信用卡、支援雙向同步與第 2 張卡建立／自動回補連結。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class BankAccountLinkingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun computeUnconfiguredCycleBanks_filtersActiveSources_andRespectsDismissedAndAliases() {
        val installments = listOf(
            InstallmentItem(
                id = "inst-active-ctbc",
                itemName = "筆電",
                bankName = "中國信託",
                totalAmount = 36_000L,
                amountPerPeriod = 3_000L,
                totalPeriods = 12,
                remainingPeriods = 6,
                billingDay = 15,
                purchaseDate = "2026-01-10",
                category = InstallmentCategory.ELECTRONICS.name
            ),
            InstallmentItem(
                id = "inst-paidoff-fubon",
                itemName = "耳機",
                bankName = "台北富邦",
                totalAmount = 6_000L,
                amountPerPeriod = 1_000L,
                totalPeriods = 6,
                remainingPeriods = 0,
                billingDay = 15,
                purchaseDate = "2025-01-10",
                category = InstallmentCategory.ELECTRONICS.name
            ),
            InstallmentItem(
                id = "inst-alias-esun",
                itemName = "螢幕",
                bankName = "玉山銀行",
                totalAmount = 12_000L,
                amountPerPeriod = 1_000L,
                totalPeriods = 12,
                remainingPeriods = 10,
                billingDay = 25,
                purchaseDate = "2026-02-01",
                category = InstallmentCategory.ELECTRONICS.name
            ),
            InstallmentItem(
                id = "inst-dismissed-cathay",
                itemName = "相機",
                bankName = "國泰世華銀行",
                totalAmount = 24_000L,
                amountPerPeriod = 2_000L,
                totalPeriods = 12,
                remainingPeriods = 8,
                billingDay = 20,
                purchaseDate = "2026-02-15",
                category = InstallmentCategory.ELECTRONICS.name
            )
        )
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-card-taishin",
                name = "台新黑狗卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "台新銀行"
            ),
            BookkeepingAccount(
                id = "acct-ewallet-sinopac",
                name = "街口支付",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "永豐銀行"
            ),
            BookkeepingAccount(
                id = "acct-bank-first",
                name = "第一活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "第一銀行"
            )
        )
        val configured = listOf(
            BankSetting(
                id = "b-esun",
                bankName = "玉山",
                statementClosingDay = 10,
                paymentDueDay = 25
            )
        )
        val dismissedKeys = setOf(StatementReconciliationEngine.normalizeBankKey("國泰世華"))

        val unconfigured = LedgerViewModel.computeUnconfiguredCycleBanks(
            installments = installments,
            bankSettings = configured,
            accounts = accounts,
            dismissedBankKeys = dismissedKeys
        )

        assertEquals(listOf("中國信託", "台新銀行"), unconfigured)
    }

    @Test
    fun accountBalanceEngine_1toN_returnsMultipleCardsAndAllLinkedAccountsForBank() {
        val accounts = listOf(
            BookkeepingAccount(
                id = "c-cube",
                name = "CUBE 卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華",
                sortOrder = 1
            ),
            BookkeepingAccount(
                id = "c-eva",
                name = "長榮航空聯名卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華商業銀行",
                sortOrder = 2
            ),
            BookkeepingAccount(
                id = "w-linepay",
                name = "LINE Pay",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "國泰世華",
                sortOrder = 3
            ),
            BookkeepingAccount(
                id = "b-koko",
                name = "國泰活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "國泰世華",
                sortOrder = 4
            ),
            BookkeepingAccount(
                id = "c-other",
                name = "玉山 U Bear",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "玉山銀行",
                sortOrder = 5
            )
        )

        val cards = AccountBalanceEngine.findMatchingCreditCardAccounts("國泰世華銀行", accounts)
        assertEquals(listOf("c-cube", "c-eva"), cards.map { it.id })

        val allLinked = AccountBalanceEngine.findLinkedAccountsForBank("國泰世華銀行", accounts)
        assertEquals(listOf("c-cube", "c-eva", "b-koko", "w-linepay"), allLinked.map { it.id })
    }

    @Test
    fun statementReconciliation_bidirectionalCardSelection_secondCardCreation_andLinkBackfill() {
        val banks = listOf(
            BankSetting(id = "b-cathay", bankName = "國泰世華", statementClosingDay = 5, paymentDueDay = 20),
            BankSetting(id = "b-esun", bankName = "玉山銀行", statementClosingDay = 12, paymentDueDay = 27)
        )
        val esunCard = BookkeepingAccount(
            id = "acct-esun-ubear",
            name = "U Bear 卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "玉山銀行"
        )
        val unlinkedCustomCard = BookkeepingAccount(
            id = "acct-custom-card",
            name = "主力卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = ""
        )
        val initialResolution = StatementBankResolution(
            detectedBankName = "國泰世華",
            matchedExistingBank = banks.first(),
            mode = StatementBankMode.USE_EXISTING,
            selectedExistingBankName = "國泰世華",
            newBankName = "",
            statementClosingDay = 5,
            paymentDueDay = 20,
            accountBindingMode = StatementAccountBindingMode.CREATE_NEW_CARD,
            newCardAccountName = "國泰世華信用卡"
        )

        // 1. 點選玉山 U Bear 卡 -> 雙向同步銀行與結帳／繳款日
        val synced = StatementReconciliationEngine.applyCreditCardSelection(
            resolution = initialResolution,
            selectedCard = esunCard,
            existingBanks = banks,
            isEnglish = false
        )
        assertEquals(StatementBankMode.USE_EXISTING, synced.mode)
        assertEquals("玉山銀行", synced.selectedExistingBankName)
        assertEquals(12, synced.statementClosingDay)
        assertEquals(27, synced.paymentDueDay)
        assertEquals("acct-esun-ubear", synced.selectedAccountId)

        // 2. 同銀行建立第 2 張卡（僅有分期／消費項目也可建立新信用卡帳戶）
        val secondCardResolution = synced.copy(
            accountBindingMode = StatementAccountBindingMode.CREATE_NEW_CARD,
            newCardAccountName = "玉山 Unicard"
        )
        val singleItem = ReviewableStatementItem(
            id = "i-1",
            title = "咖啡",
            amount = 150L,
            transactionDate = "2026-05-10",
            originalKind = StatementLineKind.SINGLE,
            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
            currentPeriod = 1,
            totalPeriods = 1,
            remainingPeriods = 0,
            totalInstallmentAmount = 150L,
            dailyCategory = DailyExpenseCategory.FOOD.name,
            installmentCategory = InstallmentCategory.OTHER.name,
            notes = "",
            matchInfo = StatementMatchInfo.NewItem,
            decision = StatementItemDecision.ADD_NEW
        )
        val createCardCommit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = secondCardResolution,
            items = listOf(singleItem),
            existingBanks = banks,
            existingAccounts = listOf(esunCard),
            settlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
            isEnglish = false
        )
        assertNotNull(createCardCommit.newBookkeepingAccount)
        assertEquals("玉山 Unicard", createCardCommit.newBookkeepingAccount?.name)
        assertEquals("玉山銀行", createCardCommit.newBookkeepingAccount?.linkedBankName)
        assertNull(createCardCommit.accountToUpdateLink)

        // 3. 選用未填寫歸屬銀行的自訂信用卡 -> 匯入時自動回補 linkedBankName
        val unlinkedResolution = synced.copy(
            accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
            selectedAccountId = unlinkedCustomCard.id
        )
        val backfillCommit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = unlinkedResolution,
            items = listOf(singleItem),
            existingBanks = banks,
            existingAccounts = listOf(esunCard, unlinkedCustomCard),
            settlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
            isEnglish = false
        )
        assertNotNull(backfillCommit.accountToUpdateLink)
        assertEquals(unlinkedCustomCard.id, backfillCommit.accountToUpdateLink?.id)
        assertEquals("玉山銀行", backfillCommit.accountToUpdateLink?.linkedBankName)
    }

    @Test
    fun bankSettingsDialog_rowClickAndQuickAdd_autoFillsDatesAndDisplaysLinkedAccounts() {
        val banks = listOf(
            BankSetting(id = "b-esun", bankName = "玉山銀行", statementClosingDay = 7, paymentDueDay = 22)
        )
        val accounts = listOf(
            BookkeepingAccount(
                id = "c-1",
                name = "U Bear",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "玉山銀行"
            ),
            BookkeepingAccount(
                id = "w-1",
                name = "全支付",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "玉山銀行"
            )
        )
        var capturedQuickAdd: Pair<BookkeepingAccountType, String>? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                BankSettingsDialog(
                    bankSettings = banks,
                    existingBanks = listOf("玉山銀行", "中國信託"),
                    unconfiguredBanks = listOf("中國信託"),
                    accounts = accounts,
                    onQuickAddAccountForBank = { type, bankName ->
                        capturedQuickAdd = type to bankName
                    },
                    onDismiss = {},
                    onSaveBank = { _, _ -> },
                    onDeleteBank = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 點擊整列銀行設定即自動帶入銀行名稱、結帳日與繳款日，並展開關聯帳戶面板
        composeRule.onNodeWithTag("bank_setting_row_b-esun").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bank_setting_name_input").assertTextContains("玉山銀行")
        composeRule.onNodeWithTag("bank_setting_closing_input").assertTextContains("7", substring = true)
        composeRule.onNodeWithTag("bank_setting_due_input").assertTextContains("22", substring = true)
        composeRule.onNodeWithTag("bank_setting_linked_accounts_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bank_linked_account_badge_c-1").assertIsDisplayed()
        composeRule.onNodeWithTag("bank_linked_account_badge_w-1").assertIsDisplayed()

        // 點擊快速新增行動支付按鈕
        composeRule.onNodeWithTag("bank_quick_add_e_wallet_btn").performScrollTo().performClick()
        assertEquals(BookkeepingAccountType.E_WALLET to "玉山銀行", capturedQuickAdd)
    }

    @Test
    fun bookkeepingAccountForm_ewalletSupportsLinkedBank_andSavesIt() {
        var savedAccount: BookkeepingAccount? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                BookkeepingAccountFormContent(
                    initialAccount = null,
                    existingBanks = listOf("國泰世華", "玉山銀行"),
                    canDelete = false,
                    isEnglish = false,
                    initialPrefillType = BookkeepingAccountType.E_WALLET,
                    initialPrefillBankName = "國泰世華",
                    onDismiss = {},
                    onSave = { acct, _ -> savedAccount = acct },
                    onDelete = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account_form_linked_bank_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_form_linked_bank_input").assertTextContains("國泰世華")
        composeRule.onNodeWithTag("account_form_name_input").performScrollTo().performTextInput("LINE Pay")
        composeRule.onNodeWithTag("account_form_save_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedAccount)
        assertEquals(BookkeepingAccountType.E_WALLET, savedAccount?.type)
        assertEquals("LINE Pay", savedAccount?.name)
        assertEquals("國泰世華", savedAccount?.linkedBankName)
    }

    @Test
    fun installmentFormDialog_creditCardQuickPick_autoFillsBankName() {
        val creditCards = listOf(
            BookkeepingAccount(
                id = "c-cube",
                name = "CUBE 卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華"
            )
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                InstallmentFormDialog(
                    initialItem = null,
                    existingBanks = listOf("國泰世華", "玉山銀行"),
                    bankSettings = listOf(
                        BankSetting(id = "b-1", bankName = "國泰世華", statementClosingDay = 5, paymentDueDay = 20)
                    ),
                    customCategories = emptyList(),
                    isEnglish = false,
                    creditCardAccounts = creditCards,
                    onDismiss = {},
                    onSave = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("installment_card_chip_c-cube").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("input_bank_name").assertTextContains("國泰世華")
    }

    @Test
    fun dailyQuickEntry_showsBankRowForEwalletAndSavings_hidesHistoryTemplates_andSavesSelectedBank() {
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金",
                type = BookkeepingAccountType.CASH
            ),
            BookkeepingAccount(
                id = "acct-ewallet",
                name = "LINE Pay",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "國泰世華"
            ),
            BookkeepingAccount(
                id = "acct-bank",
                name = "薪轉活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "玉山銀行"
            )
        )
        var savedExpense: DailyExpense? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-05-10",
                    editingExpense = null,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-cash",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    quickTemplates = listOf(
                        DailyQuickTemplate(
                            id = "tpl-1",
                            title = "拿鐵",
                            amount = 120L,
                            category = "FOOD"
                        )
                    ),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    existingBanks = listOf("國泰世華", "玉山銀行", "台新銀行"),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { exp, _, _ -> savedExpense = exp },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 上方歷史快捷模板列已移除，畫面保持清爽
        assertTrue(composeRule.onAllNodesWithTag("quick_templates_row").fetchSemanticsNodes().isEmpty())

        // 現金帳戶不顯示銀行快選列
        assertTrue(composeRule.onAllNodesWithTag("quick_entry_bank_row").fetchSemanticsNodes().isEmpty())

        // 切換為行動支付帳戶 -> 顯示銀行列並自動帶入國泰世華，改選台新銀行後儲存
        composeRule.onNodeWithTag("quick_acct_acct-ewallet").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_bank_row").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_bank_台新銀行").performClick()

        // 計算機預設收合：先點擊金額條展開後再輸入 120 並儲存
        assertTrue(composeRule.onAllNodesWithTag("calc_key_1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("quick_calc_amount_bar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calc_key_1").performClick()
        composeRule.onNodeWithTag("calc_key_2").performClick()
        composeRule.onNodeWithTag("calc_key_0").performClick()
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedExpense)
        assertEquals(DailyPaymentMethod.MOBILE_PAY, savedExpense?.paymentMethod)
        assertEquals("台新銀行", savedExpense?.bankName)
    }

    @Test
    fun quickEntrySheet_prefilledAmountCanSaveWhileKeypadStaysCollapsed() {
        val editing = DailyExpense(
            id = "dexp-edit-1",
            title = "拿鐵",
            amount = 250L,
            category = "FOOD",
            paymentMethod = DailyPaymentMethod.CASH,
            accountId = "acct-cash",
            expenseDate = "2026-05-10"
        )
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金",
                type = BookkeepingAccountType.CASH
            )
        )
        var savedExpense: DailyExpense? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-05-10",
                    editingExpense = editing,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-cash",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { exp, _, _ -> savedExpense = exp },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 預設收合：金額條可見但數字鍵未展開，可直接完成儲存
        composeRule.onNodeWithTag("quick_calc_amount_bar").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("calc_key_1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedExpense)
        assertEquals(250L, savedExpense?.amount)
        assertEquals("拿鐵", savedExpense?.title)
    }

    @Test
    fun statementImportSheet_listsOnlyCreditCards_showsMultiCardHint_andTriggersSelectCallback() {
        val banks = listOf(
            BankSetting(id = "b-cathay", bankName = "國泰世華", statementClosingDay = 5, paymentDueDay = 20),
            BankSetting(id = "b-esun", bankName = "玉山銀行", statementClosingDay = 12, paymentDueDay = 27)
        )
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金",
                type = BookkeepingAccountType.CASH
            ),
            BookkeepingAccount(
                id = "acct-cube",
                name = "CUBE 卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華"
            ),
            BookkeepingAccount(
                id = "acct-eva",
                name = "長榮聯名卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華"
            ),
            BookkeepingAccount(
                id = "acct-ubear",
                name = "U Bear",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "玉山銀行"
            )
        )
        val state = StatementImportSessionState.ReviewReady(
            fileName = "202605_cathay.pdf",
            statementMonth = "2026-05",
            bankResolution = StatementBankResolution(
                detectedBankName = "國泰世華",
                matchedExistingBank = banks.first(),
                mode = StatementBankMode.USE_EXISTING,
                selectedExistingBankName = "國泰世華",
                newBankName = "",
                statementClosingDay = 5,
                paymentDueDay = 20,
                accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
                matchedAccountId = "acct-cube",
                selectedAccountId = "acct-cube"
            ),
            items = listOf(
                ReviewableStatementItem(
                    id = "item-1",
                    title = "星巴克",
                    amount = 165L,
                    transactionDate = "2026-05-03",
                    originalKind = StatementLineKind.SINGLE,
                    targetDestination = StatementTargetDestination.DAILY_EXPENSE,
                    currentPeriod = 1,
                    totalPeriods = 1,
                    remainingPeriods = 0,
                    totalInstallmentAmount = 165L,
                    dailyCategory = DailyExpenseCategory.FOOD.name,
                    installmentCategory = InstallmentCategory.OTHER.name,
                    notes = "",
                    matchInfo = StatementMatchInfo.NewItem,
                    decision = StatementItemDecision.ADD_NEW
                )
            )
        )
        var clickedCardId: String? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = state,
                    existingBanks = banks,
                    existingAccounts = accounts,
                    customDailyCategories = emptyList(),
                    customInstallmentCategories = emptyList(),
                    isEnglish = false,
                    onPickAnotherPdf = {},
                    onSubmitPassword = {},
                    onTogglePageSelection = {},
                    onToggleSelectAllPages = {},
                    onAnalyzeSelectedPages = {},
                    onReturnToPageSelection = {},
                    onUpdateBankResolution = {},
                    onSelectCreditCard = { card -> clickedCardId = card.id },
                    onUpdateReviewItem = { _, _ -> },
                    onSwitchItemDestination = { _, _ -> },
                    onConfirmCommit = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 絕不混入現金帳戶，僅列出信用卡並顯示多卡合併帳單提示
        assertTrue(composeRule.onAllNodesWithTag("statement_bind_acct_acct-cash").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("statement_multi_card_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_bind_acct_acct-cube").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_bind_acct_acct-eva").assertIsDisplayed()

        // 點擊玉山 U Bear 信用卡觸發雙向回呼
        composeRule.onNodeWithTag("statement_bind_acct_acct-ubear").performClick()
        assertEquals("acct-ubear", clickedCardId)
    }

    @Test
    fun computeUnconfiguredCycleBanks_deduplicatesAliasesFromSameBankGroup() {
        val installments = listOf(
            InstallmentItem(
                id = "inst-short",
                itemName = "手機",
                bankName = "國泰",
                totalAmount = 24_000L,
                amountPerPeriod = 2_000L,
                totalPeriods = 12,
                remainingPeriods = 10,
                billingDay = 20,
                purchaseDate = "2026-01-10",
                category = InstallmentCategory.ELECTRONICS.name
            ),
            InstallmentItem(
                id = "inst-full",
                itemName = "手錶",
                bankName = "國泰世華",
                totalAmount = 12_000L,
                amountPerPeriod = 1_000L,
                totalPeriods = 12,
                remainingPeriods = 8,
                billingDay = 20,
                purchaseDate = "2026-02-10",
                category = InstallmentCategory.ELECTRONICS.name
            )
        )

        val result = LedgerViewModel.computeUnconfiguredCycleBanks(
            installments = installments,
            bankSettings = emptyList(),
            accounts = emptyList(),
            dismissedBankKeys = emptySet()
        )

        assertEquals(1, result.size)
        assertTrue(StatementReconciliationEngine.isSameBank(result.first(), "國泰世華"))
    }

    @Test
    fun accountBalanceEngine_formatLinkedAccountsSummaryNames_handlesLocaleAndOverflow() {
        val accounts = listOf(
            BookkeepingAccount(id = "c1", name = "CUBE 卡", type = BookkeepingAccountType.CREDIT_CARD),
            BookkeepingAccount(id = "c2", name = "長榮聯名卡", type = BookkeepingAccountType.CREDIT_CARD),
            BookkeepingAccount(id = "w1", name = "LINE Pay", type = BookkeepingAccountType.E_WALLET)
        )

        assertEquals("CUBE 卡、長榮聯名卡 +1", AccountBalanceEngine.formatLinkedAccountsSummaryNames(accounts, isEnglish = false))
        assertEquals("CUBE 卡, 長榮聯名卡 +1", AccountBalanceEngine.formatLinkedAccountsSummaryNames(accounts, isEnglish = true))
        assertEquals("CUBE 卡、長榮聯名卡", AccountBalanceEngine.formatLinkedAccountsSummaryNames(accounts.take(2), isEnglish = false))
    }

    @Test
    fun installmentFormDialog_hidesGenericDefaultCreditCardWithoutLinkedBank() {
        val creditCards = listOf(
            BookkeepingAccount(
                id = AccountBalanceEngine.DEFAULT_CREDIT_ID,
                name = "信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = ""
            ),
            BookkeepingAccount(
                id = "c-cube",
                name = "CUBE 卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華"
            )
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                InstallmentFormDialog(
                    initialItem = null,
                    existingBanks = listOf("國泰世華"),
                    bankSettings = emptyList(),
                    customCategories = emptyList(),
                    isEnglish = false,
                    creditCardAccounts = creditCards,
                    onDismiss = {},
                    onSave = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue(
            composeRule.onAllNodesWithTag("installment_card_chip_${AccountBalanceEngine.DEFAULT_CREDIT_ID}")
                .fetchSemanticsNodes()
                .isEmpty()
        )
        composeRule.onNodeWithTag("installment_card_chip_c-cube").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun statementReconciliation_duplicateNewCardName_fallsBackTargetAccountToExistingCard() {
        val bank = BankSetting(id = "b-esun", bankName = "玉山銀行", statementClosingDay = 12, paymentDueDay = 27)
        val existingDuplicateCard = BookkeepingAccount(
            id = "acct-esun-dup",
            name = "玉山 Unicard",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "玉山銀行"
        )
        val otherBankCard = BookkeepingAccount(
            id = "acct-cathay",
            name = "國泰 CUBE",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "國泰世華"
        )
        val resolution = StatementBankResolution(
            detectedBankName = "玉山銀行",
            matchedExistingBank = bank,
            mode = StatementBankMode.USE_EXISTING,
            selectedExistingBankName = "玉山銀行",
            newBankName = "",
            statementClosingDay = 12,
            paymentDueDay = 27,
            accountBindingMode = StatementAccountBindingMode.CREATE_NEW_CARD,
            selectedAccountId = otherBankCard.id,
            newCardAccountName = "玉山 Unicard"
        )
        val item = ReviewableStatementItem(
            id = "i-dup",
            title = "高鐵",
            amount = 700L,
            transactionDate = "2026-05-12",
            originalKind = StatementLineKind.SINGLE,
            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
            currentPeriod = 1,
            totalPeriods = 1,
            remainingPeriods = 0,
            totalInstallmentAmount = 700L,
            dailyCategory = DailyExpenseCategory.TRANSPORT.name,
            installmentCategory = InstallmentCategory.OTHER.name,
            notes = "",
            matchInfo = StatementMatchInfo.NewItem,
            decision = StatementItemDecision.ADD_NEW
        )

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = resolution,
            items = listOf(item),
            existingBanks = listOf(bank),
            existingAccounts = listOf(otherBankCard, existingDuplicateCard),
            settlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
            isEnglish = false
        )

        assertNull(commit.newBookkeepingAccount)
        assertEquals(existingDuplicateCard.id, commit.dailyExpenseUpserts.single().expense.accountId)
    }

    @Test
    fun formatPaymentSourceLabel_formatsBankDashMethod_forCreditMobileBankAndCash() {
        val genericCard = BookkeepingAccount(
            id = "c-default",
            name = "信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = ""
        )
        val esunCard = BookkeepingAccount(
            id = "c-ubear",
            name = "U Bear",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "玉山銀行"
        )
        val ctbcCard = BookkeepingAccount(
            id = "c-ctbc",
            name = "中信信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "中國信託"
        )
        val taishinFullCard = BookkeepingAccount(
            id = "c-taishin",
            name = "台新銀行黑狗卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "台新銀行"
        )
        val bankSavings = BookkeepingAccount(
            id = "b-first",
            name = "薪轉活存",
            type = BookkeepingAccountType.BANK,
            linkedBankName = "第一銀行"
        )

        // 1. 單筆已選銀行 + 通用信用卡帳戶 -> 銀行名稱-未關聯信用卡（或未傳標籤時退回支付方式）
        assertEquals(
            "台新銀行-未關聯信用卡",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                expenseBankName = "台新銀行",
                account = genericCard,
                paymentMethodLabel = "刷卡",
                unlinkedCreditCardLabel = "未關聯信用卡"
            )
        )
        // 1b. 舊資料跨行錯配（台新銀行誤指中信信用卡）-> 絕不顯示中信信用卡，改顯示台新銀行-未關聯信用卡
        assertEquals(
            "台新銀行-未關聯信用卡",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                expenseBankName = "台新銀行",
                account = ctbcCard,
                paymentMethodLabel = "刷卡",
                unlinkedCreditCardLabel = "未關聯信用卡"
            )
        )
        // 2. 已關聯具名信用卡 -> 銀行名稱-卡名
        assertEquals(
            "玉山銀行-U Bear",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                expenseBankName = "",
                account = esunCard,
                paymentMethodLabel = "刷卡",
                unlinkedCreditCardLabel = "未關聯信用卡"
            )
        )
        assertEquals(
            "中國信託-中信信用卡",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                expenseBankName = "中國信託",
                account = ctbcCard,
                paymentMethodLabel = "刷卡",
                unlinkedCreditCardLabel = "未關聯信用卡"
            )
        )
        // 2b. 卡名已含銀行全名時不重複
        assertEquals(
            "台新銀行黑狗卡",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                expenseBankName = "台新銀行",
                account = taishinFullCard,
                paymentMethodLabel = "刷卡",
                unlinkedCreditCardLabel = "未關聯信用卡"
            )
        )
        // 3. 行動支付帶銀行 -> 銀行名稱-行動支付
        assertEquals(
            "國泰世華-行動支付",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.MOBILE_PAY,
                expenseBankName = "國泰世華",
                account = null,
                paymentMethodLabel = "行動支付"
            )
        )
        // 4. 銀行活存轉帳繼承帳戶銀行 -> 銀行名稱-銀行轉帳
        assertEquals(
            "第一銀行-銀行轉帳",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
                expenseBankName = "",
                account = bankSavings,
                paymentMethodLabel = "銀行轉帳"
            )
        )
        // 5. 現金與未綁定銀行的信用卡 -> 乾淨輸出支付方式名稱
        assertEquals(
            "現金",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CASH,
                expenseBankName = "玉山銀行",
                account = null,
                paymentMethodLabel = "現金"
            )
        )
        assertEquals(
            "信用卡",
            AccountBalanceEngine.formatPaymentSourceLabel(
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                expenseBankName = "",
                account = genericCard,
                paymentMethodLabel = "信用卡"
            )
        )
    }

    @Test
    fun bankSettingsDialog_supportsEditAndBindExistingAccounts_andBottomSaveKeepsSelection() {
        val banks = listOf(
            BankSetting(id = "b-esun", bankName = "玉山銀行", statementClosingDay = 7, paymentDueDay = 22)
        )
        val linkedCard = BookkeepingAccount(
            id = "c-ubear",
            name = "U Bear",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "玉山銀行"
        )
        val unlinkedCard = BookkeepingAccount(
            id = "c-generic",
            name = "預設信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = ""
        )
        var editedAccount: BookkeepingAccount? = null
        var boundTarget: Pair<String, String>? = null
        var savedBank: BankSetting? = null
        var dismissed = false

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                BankSettingsDialog(
                    bankSettings = banks,
                    existingBanks = listOf("玉山銀行"),
                    initialSelectedBankName = "玉山銀行",
                    accounts = listOf(linkedCard, unlinkedCard),
                    onQuickAddAccountForBank = { _, _ -> },
                    onEditAccount = { editedAccount = it },
                    onBindExistingAccountToBank = { acct, bankName -> boundTarget = acct.id to bankName },
                    onDismiss = { dismissed = true },
                    onSaveBank = { setting, _ -> savedBank = setting },
                    onDeleteBank = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. 中間已不再有「取消編輯」按鈕；底部「關閉」與「更新銀行設定」並列顯示
        assertTrue(composeRule.onAllNodesWithText("取消編輯").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("close_bank_settings_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("save_bank_setting_btn").assertIsDisplayed()

        // 2. 點擊已關聯帳戶晶片觸發帳戶編輯／刪除流程
        composeRule.onNodeWithTag("bank_linked_account_badge_c-ubear").performScrollTo().performClick()
        assertEquals("c-ubear", editedAccount?.id)

        // 3. 點擊「綁定既有帳戶」晶片觸發一鍵關聯至此銀行
        composeRule.onNodeWithTag("bank_bind_existing_account_c-generic").performScrollTo().performClick()
        assertEquals("c-generic" to "玉山銀行", boundTarget)

        // 4. 點擊底部儲存按鈕會儲存並自動關閉彈窗
        composeRule.onNodeWithTag("save_bank_setting_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("玉山銀行", savedBank?.bankName)
        assertTrue(dismissed)
    }

    @Test
    fun dailyQuickEntry_bankChipSelection_preservesOrderAndMarksSelected() {
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-card",
                name = "信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = ""
            )
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-05-10",
                    editingExpense = null,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-card",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    existingBanks = listOf("國泰世華", "玉山銀行", "台新銀行"),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { _, _, _ -> },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 點選位於第三順位的「台新銀行」
        composeRule.onNodeWithTag("quick_bank_台新銀行").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 確認選中狀態生效，且橫向順序維持「國泰世華 < 玉山銀行 < 台新銀行」不跳到第一位
        composeRule.onNodeWithTag("quick_bank_台新銀行").assertIsSelected()
        val cathayBounds = composeRule.onNodeWithTag("quick_bank_國泰世華").getUnclippedBoundsInRoot()
        val esunBounds = composeRule.onNodeWithTag("quick_bank_玉山銀行").getUnclippedBoundsInRoot()
        val taishinBounds = composeRule.onNodeWithTag("quick_bank_台新銀行").getUnclippedBoundsInRoot()
        assertTrue(
            "Selected bank chip should stay in place instead of jumping to first position",
            cathayBounds.left < esunBounds.left && esunBounds.left < taishinBounds.left
        )
    }

    @Test
    fun resolveAccountIdForExpense_neverMapsCrossBankMismatchToWrongCard() {
        val ctbcCard = BookkeepingAccount(
            id = "acct-ctbc",
            name = "中信信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "中國信託"
        )
        val taishinCard = BookkeepingAccount(
            id = "acct-taishin",
            name = "台新信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "台新銀行"
        )
        val mismatchedExpense = DailyExpense(
            id = "exp-mrt",
            title = "臺北大眾捷運",
            amount = 45L,
            category = "TRANSPORT",
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "台新銀行",
            accountId = ctbcCard.id,
            expenseDate = "2026-12-10"
        )

        // 無台新信用卡時回傳 ""，絕不歸入中信信用卡
        assertEquals("", AccountBalanceEngine.resolveAccountIdForExpense(mismatchedExpense, listOf(ctbcCard)))

        // 補建台新信用卡後自動歸入台新信用卡
        assertEquals(
            taishinCard.id,
            AccountBalanceEngine.resolveAccountIdForExpense(mismatchedExpense, listOf(ctbcCard, taishinCard))
        )
    }

    @Test
    fun dailyExpenseEngine_itemRebateNoteHelpers_roundTripAndStrip() {
        val formattedZh = DailyExpenseEngine.formatItemRebateNote(45L, 10L, isEnglish = false)
        assertEquals("原額 NT$45 · 折抵 -NT$10", formattedZh)
        assertEquals(45L to 10L, DailyExpenseEngine.parseItemRebateNote(formattedZh))

        val formattedEn = DailyExpenseEngine.formatItemRebateNote(1200L, 150L, isEnglish = true)
        assertEquals("Orig. NT$1,200 · Rebate -NT$150", formattedEn)
        assertEquals(1200L to 150L, DailyExpenseEngine.parseItemRebateNote(formattedEn))

        val merged = DailyExpenseEngine.mergeItemRebateIntoNotes(
            existingNotes = "上班通勤 · 原額 NT$45 · 折抵 -NT$5",
            originalAmount = 45L,
            rebateAmount = 10L,
            isEnglish = false
        )
        assertEquals("上班通勤 · 原額 NT$45 · 折抵 -NT$10", merged)
        assertEquals("上班通勤", DailyExpenseEngine.stripItemRebateNote(merged))
        assertEquals(
            "上班通勤",
            DailyExpenseEngine.mergeItemRebateIntoNotes(merged, 45L, 0L, isEnglish = false)
        )
        // 不合法（折抵 >= 原額）應回傳 null
        assertNull(DailyExpenseEngine.parseItemRebateNote("原額 NT$30 · 折抵 -NT$30"))
    }

    @Test
    fun statementReconciliation_doesNotFallbackToOtherBanksBoundCard() {
        val ctbcCard = BookkeepingAccount(
            id = "acct-ctbc",
            name = "中信信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "中國信託"
        )
        val resolution = StatementBankResolution(
            detectedBankName = "台新銀行",
            matchedExistingBank = null,
            mode = StatementBankMode.CREATE_NEW,
            selectedExistingBankName = "",
            newBankName = "台新銀行",
            statementClosingDay = 21,
            paymentDueDay = 6
        )

        val bound = StatementReconciliationEngine.applyAccountBindingForBank(
            resolution = resolution,
            existingAccounts = listOf(ctbcCard),
            isEnglish = false
        )
        assertEquals(StatementAccountBindingMode.CREATE_NEW_CARD, bound.accountBindingMode)
        assertEquals("", bound.selectedAccountId)
    }

    @Test
    fun dailyQuickEntry_lockedBankCard_hidesOtherBanks_andShowsUnlinkedCardOption() {
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金錢包",
                type = BookkeepingAccountType.CASH
            ),
            BookkeepingAccount(
                id = "acct-ctbc",
                name = "中信信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "中國信託"
            )
        )
        var savedExpense: DailyExpense? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-12-10",
                    editingExpense = null,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-ctbc",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    existingBanks = listOf("中國信託", "台新銀行", "玉山銀行"),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { exp, _, _ -> savedExpense = exp },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 選定已綁定中國信託的信用卡 -> 鎖定顯示中國信託，不顯示台新銀行晶片
        composeRule.onNodeWithTag("quick_entry_bank_locked_badge").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("quick_bank_台新銀行").fetchSemanticsNodes().isEmpty())

        // 沒有通用信用卡時仍出現「刷卡（其他銀行）」選項，可記一筆台新銀行刷卡且 accountId 為空
        composeRule.onNodeWithTag("quick_acct_unlinked_card").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_bank_台新銀行").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_calc_amount_bar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calc_key_4").performClick()
        composeRule.onNodeWithTag("calc_key_5").performClick()
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedExpense)
        assertEquals(DailyPaymentMethod.CREDIT_CARD, savedExpense?.paymentMethod)
        assertEquals("", savedExpense?.accountId)
        assertEquals("台新銀行", savedExpense?.bankName)
        assertEquals(45L, savedExpense?.amount)
    }

    @Test
    fun dailyQuickEntry_editingLegacyCrossBankMismatch_unlinksAndOffersCreateCard() {
        val ctbcCard = BookkeepingAccount(
            id = "acct-ctbc",
            name = "中信信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "中國信託"
        )
        val mismatchedExpense = DailyExpense(
            id = "exp-mrt-legacy",
            title = "臺北大眾捷運",
            amount = 45L,
            category = "TRANSPORT",
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "台新銀行",
            accountId = ctbcCard.id,
            expenseDate = "2026-12-10"
        )
        var requestedCreateBank: String? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-12-10",
                    editingExpense = mismatchedExpense,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = listOf(ctbcCard),
                    accountBalances = emptyMap(),
                    lastAccountId = ctbcCard.id,
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    existingBanks = listOf("中國信託", "台新銀行"),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { _, _, _ -> },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onQuickCreateCreditCard = { bank -> requestedCreateBank = bank },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("quick_entry_unlinked_card_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_entry_create_card_btn").performScrollTo().performClick()
        assertEquals("台新銀行", requestedCreateBank)
    }

    @Test
    fun dailyQuickEntry_itemRebateAndNegativeRebateSwitch_workAndValidate() {
        val accounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金錢包",
                type = BookkeepingAccountType.CASH
            )
        )
        val editingWithRebate = DailyExpense(
            id = "exp-rebate-1",
            title = "咖啡",
            amount = 35L,
            category = "FOOD",
            paymentMethod = DailyPaymentMethod.CASH,
            accountId = "acct-cash",
            expenseDate = "2026-12-10",
            notes = "早鳥 · 原額 NT$45 · 折抵 -NT$10"
        )
        var savedExpense: DailyExpense? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-12-10",
                    editingExpense = editingWithRebate,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = accounts,
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-cash",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { exp, _, _ -> savedExpense = exp },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 獨立負數折抵開關與單筆折抵預覽皆直接可見（原額 45 - 折抵 10 = 35）
        composeRule.onNodeWithTag("quick_entry_rebate_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_entry_item_rebate_preview").performScrollTo().assertIsDisplayed()

        // 儲存後維持 amount=35 與標準化備註
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedExpense)
        assertEquals(35L, savedExpense?.amount)
        assertEquals("早鳥 · 原額 NT$45 · 折抵 -NT$10", savedExpense?.notes)

        // 再輸入非法折抵（450 >= 45）應顯示錯誤並停用儲存按鈕
        composeRule.onNodeWithTag("quick_entry_item_rebate_input").performScrollTo().performTextInput("0")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_item_rebate_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_entry_save_done_btn").assertIsNotEnabled()
    }

    @Test
    fun dailyExpenseEngine_fixedIncomeProjectsToLedgerAndCalendar_withPerMonthAndCrossMonthOverrides() {
        val salary = IncomeRecord(
            id = "inc-salary",
            title = "本業薪資",
            category = IncomeCategory.SALARY.name,
            kind = IncomeKind.FIXED_MONTHLY,
            amount = 65_000L,
            receivedDate = "2026-11-05",
            active = true
        )
        val overrides = mapOf(
            "inc-salary|2026-12" to "2026-12-04",
            "inc-salary|2027-01" to "2026-12-31"
        )

        // 2026-11 不受覆寫影響，仍落在 2026-11-05
        val nov = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = java.time.YearMonth.of(2026, 11),
            allIncomes = listOf(salary),
            fixedIncomeDateOverrides = overrides
        )
        assertEquals(65_000L, nov.monthIncomeTotal)
        assertEquals("2026-11-05", nov.ledgerDayGroups.single().dateIso)
        assertEquals(65_000L, nov.calendarCells.first { it.dateIso == "2026-11-05" }.incomeTotal)

        // 2026-12 同時包含 2026-12 改至 12/04 與 2027-01 提早至 12/31 兩筆入帳
        val dec = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = java.time.YearMonth.of(2026, 12),
            allIncomes = listOf(salary),
            fixedIncomeDateOverrides = overrides
        )
        assertEquals(130_000L, dec.monthIncomeTotal)
        assertEquals(listOf("2026-12-31", "2026-12-04"), dec.ledgerDayGroups.map { it.dateIso })
        assertEquals(65_000L, dec.calendarCells.first { it.dateIso == "2026-12-04" }.incomeTotal)
        assertEquals(65_000L, dec.calendarCells.first { it.dateIso == "2026-12-31" }.incomeTotal)

        // 2027-01 因已提早至 2026-12-31，不再重複計入 2027-01
        val jan = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = java.time.YearMonth.of(2027, 1),
            allIncomes = listOf(salary),
            fixedIncomeDateOverrides = overrides
        )
        assertEquals(0L, jan.monthIncomeTotal)
        assertTrue(jan.ledgerDayGroups.isEmpty())
    }

    @Test
    fun dailyQuickEntry_fixedIncomeOverride_showsBannerAndResetsToDefaultDate() {
        val salary = IncomeRecord(
            id = "inc-salary-ui",
            title = "本業薪資",
            category = IncomeCategory.SALARY.name,
            kind = IncomeKind.FIXED_MONTHLY,
            amount = 65_000L,
            receivedDate = "2026-12-04",
            active = true
        )
        var savedIncome: IncomeRecord? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.INCOME,
                    initialDateIso = "2026-12-04",
                    editingExpense = null,
                    editingTransfer = null,
                    editingIncome = salary,
                    editingFixedIncomeCycle = "2026-12",
                    defaultFixedIncomeDay = 5,
                    prefilledInvoice = null,
                    accounts = listOf(
                        BookkeepingAccount(id = "acct-bank", name = "薪轉活存", type = BookkeepingAccountType.BANK)
                    ),
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-bank",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = emptyMap(),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { _, _, _ -> },
                    onSaveIncome = { rec, _, _ -> savedIncome = rec },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("quick_entry_fixed_income_date_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_entry_reset_fixed_date_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_entry_save_done_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedIncome)
        assertEquals("2026-12-05", savedIncome?.receivedDate)
    }

    @Test
    fun bookkeepingAccountForm_bankChipRows_haveCompactVerticalSpacing() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                BookkeepingAccountFormContent(
                    initialAccount = BookkeepingAccount(
                        id = "acct-ctbc",
                        name = "中信信用卡",
                        type = BookkeepingAccountType.CREDIT_CARD,
                        linkedBankName = "中國信託"
                    ),
                    existingBanks = listOf(
                        "上海銀行", "中國信託", "兆豐銀行", "台北富邦",
                        "台新銀行", "合作金庫", "永豐銀行", "玉山銀行"
                    ),
                    canDelete = true,
                    isEnglish = false,
                    onDismiss = {},
                    onSave = { _, _ -> },
                    onDelete = {}
                )
            }
        }
        composeRule.waitForIdle()

        val row1Bounds = composeRule.onNodeWithTag("account_form_bank_chip_上海銀行").getUnclippedBoundsInRoot()
        val row2Bounds = composeRule.onNodeWithTag("account_form_bank_chip_台北富邦").getUnclippedBoundsInRoot()
        val rowGapDp = (row2Bounds.top - row1Bounds.bottom).value
        assertTrue(
            "Expected compact vertical chip spacing <= 12dp, but was ${rowGapDp}dp",
            rowGapDp <= 12f
        )
    }

    @Test
    fun dailyQuickEntry_expenseCategoryIsSingleRowAndTitlePrecedesAccountRow() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.EXPENSE,
                    initialDateIso = "2026-12-20",
                    editingExpense = null,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = listOf(
                        BookkeepingAccount(id = "acct-cash", name = "現金錢包", type = BookkeepingAccountType.CASH),
                        BookkeepingAccount(
                            id = "acct-card",
                            name = "台新信用卡",
                            type = BookkeepingAccountType.CREDIT_CARD,
                            linkedBankName = "台新銀行"
                        )
                    ),
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-card",
                    customExpenseCategories = emptyList(),
                    customSubcategories = emptyMap(),
                    customIncomeCategories = emptyList(),
                    recentItemSuggestionsByCategory = mapOf(
                        DailyExpenseCategory.FOOD.name to listOf("燒肉時光", "麥當勞")
                    ),
                    allUsedTags = emptyList(),
                    isEnglish = false,
                    onScanInvoiceClick = {},
                    onAddCustomSubcategory = { _, _ -> },
                    onSaveExpense = { _, _, _ -> },
                    onSaveIncome = { _, _, _ -> },
                    onSaveTransfer = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 驗證支出主分類已收斂為單列橫滑晶片（首尾分類同列、總高度 <= 60dp）
        val categoryRowBounds = composeRule.onNodeWithTag("quick_entry_expense_category_row").getUnclippedBoundsInRoot()
        val firstCatBounds = composeRule.onNodeWithTag("quick_cat_${DailyExpenseCategory.FOOD.name}")
            .getUnclippedBoundsInRoot()
        val lastCatBounds = composeRule.onNodeWithTag("quick_cat_${DailyExpenseCategory.OTHER.name}")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected single-row category strip height <= 60dp, but was ${(categoryRowBounds.bottom - categoryRowBounds.top).value}dp",
            (categoryRowBounds.bottom - categoryRowBounds.top).value <= 60f
        )
        assertTrue(
            "Expected first and last expense categories on the same horizontal row",
            kotlin.math.abs((firstCatBounds.top - lastCatBounds.top).value) <= 4f
        )

        // 驗證垂直順序：主分類 -> 品項輸入框 -> 歷史常用 -> 付款帳戶列
        val titleBounds = composeRule.onNodeWithTag("quick_entry_title_input").getUnclippedBoundsInRoot()
        val suggestionsBounds = composeRule.onNodeWithTag("quick_entry_suggestions_row").getUnclippedBoundsInRoot()
        val accountRowBounds = composeRule.onNodeWithTag("quick_entry_account_row").getUnclippedBoundsInRoot()
        assertTrue("品項輸入框應位於主分類下方", categoryRowBounds.bottom <= titleBounds.top)
        assertTrue("歷史常用應緊接在品項輸入框下方", titleBounds.bottom <= suggestionsBounds.top)
        assertTrue("付款帳戶列應位於品項與歷史常用下方", suggestionsBounds.bottom <= accountRowBounds.top)
    }

    @Test
    fun dailyQuickEntry_incomeTitlePrecedesAccountRow() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyQuickEntryContent(
                    initialMode = DailyQuickEntryMode.INCOME,
                    initialDateIso = "2026-12-20",
                    editingExpense = null,
                    editingTransfer = null,
                    prefilledInvoice = null,
                    accounts = listOf(
                        BookkeepingAccount(id = "acct-bank", name = "薪轉活存", type = BookkeepingAccountType.BANK)
                    ),
                    accountBalances = emptyMap(),
                    lastAccountId = "acct-bank",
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
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        val incomeCategoryBounds = composeRule.onNodeWithTag("quick_entry_income_category_row").getUnclippedBoundsInRoot()
        val titleBounds = composeRule.onNodeWithTag("quick_entry_title_input").getUnclippedBoundsInRoot()
        val accountRowBounds = composeRule.onNodeWithTag("quick_entry_account_row").getUnclippedBoundsInRoot()
        assertTrue("收入品項輸入框應緊接在收入分類下方", incomeCategoryBounds.bottom <= titleBounds.top)
        assertTrue("入帳帳戶列應位於收入品項輸入框下方", titleBounds.bottom <= accountRowBounds.top)
    }
}
