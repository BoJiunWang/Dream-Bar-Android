package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementPdfPagePreview
import io.github.bojiunwang.dreambar.domain.model.StatementRuleAppliedReason
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.StatementImportIntroDialog
import io.github.bojiunwang.dreambar.ui.components.StatementImportSheet
import io.github.bojiunwang.dreambar.ui.screens.LedgerScreen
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
 * 檔案層級：Test / AI 辨識 PDF 信用卡帳單精靈 Compose UI 回歸測試
 * 套用模式：Robolectric + Jetpack Compose UI Test
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證帳本頁新增的「AI 讀帳單 PDF」入口按鈕在空態與有資料態皆清楚可點。
 * 2. 驗證加密 PDF 密碼解鎖畫面、頁碼多選網格，以及審核清單的新銀行建檔卡、
 *    既有項目略過／更新切換與單筆改轉分期互動皆正常運作。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class StatementImportUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ledgerScreen_doesNotRenderRedundantAiPdfImportButton() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                LedgerScreen(
                    uiState = LedgerUiState(),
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
        composeRule.waitForIdle()
        // AI 讀帳單入口已統一收斂至 MainActivity 全域 TopAppBar（global_ai_import_pdf_button）
        composeRule.onNodeWithTag("ledger_ai_import_pdf_button").assertDoesNotExist()
    }

    @Test
    fun statementImportSheet_passwordScreen_submitsEnteredPassword() {
        var submittedPassword: String? = null
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = StatementImportSessionState.PasswordRequired(
                        fileName = "202605_cathay.pdf",
                        isWrongPassword = true
                    ),
                    existingBanks = emptyList(),
                    customDailyCategories = emptyList(),
                    customInstallmentCategories = emptyList(),
                    isEnglish = false,
                    onPickAnotherPdf = {},
                    onSubmitPassword = { submittedPassword = it },
                    onTogglePageSelection = {},
                    onToggleSelectAllPages = {},
                    onAnalyzeSelectedPages = {},
                    onReturnToPageSelection = {},
                    onUpdateBankResolution = {},
                    onUpdateReviewItem = { _, _ -> },
                    onSwitchItemDestination = { _, _ -> },
                    onConfirmCommit = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("statement_password_input").performTextInput("A123456789")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statement_unlock_button")
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("A123456789", submittedPassword)
    }

    @Test
    fun statementImportSheet_pageSelection_togglesPagesAndTriggersAnalyze() {
        var analyzeCalled = false
        composeRule.setContent {
            var selected by remember { mutableStateOf(setOf(0)) }
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = StatementImportSessionState.PageSelection(
                        fileName = "202605_esun.pdf",
                        pageCount = 3,
                        thumbnails = listOf(
                            StatementPdfPagePreview(pageIndex = 0, widthPx = 100, heightPx = 140, thumbnail = null),
                            StatementPdfPagePreview(pageIndex = 1, widthPx = 100, heightPx = 140, thumbnail = null),
                            StatementPdfPagePreview(pageIndex = 2, widthPx = 100, heightPx = 140, thumbnail = null)
                        ),
                        selectedPages = selected
                    ),
                    existingBanks = emptyList(),
                    customDailyCategories = emptyList(),
                    customInstallmentCategories = emptyList(),
                    isEnglish = false,
                    onPickAnotherPdf = {},
                    onSubmitPassword = {},
                    onTogglePageSelection = { idx ->
                        selected = if (idx in selected) selected - idx else selected + idx
                    },
                    onToggleSelectAllPages = {},
                    onAnalyzeSelectedPages = { analyzeCalled = true },
                    onReturnToPageSelection = {},
                    onUpdateBankResolution = {},
                    onUpdateReviewItem = { _, _ -> },
                    onSwitchItemDestination = { _, _ -> },
                    onConfirmCommit = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("statement_page_card_2").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("statement_start_ai_btn")
            .assertIsEnabled()
            .performClick()
        assertTrue(analyzeCalled)
    }

    @Test
    fun statementImportSheet_reviewScreen_supportsNewBankAndDecisionControls() {
        var commitCalled = false
        var switchedDestination: StatementTargetDestination? = null
        val existingInstallment = InstallmentItem(
            id = "inst-existing",
            itemName = "MacBook Air 分期",
            bankName = "星展銀行",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 8,
            amountPerPeriod = 3_000L,
            billingDay = 27,
            purchaseDate = "2026-01-08",
            category = InstallmentCategory.ELECTRONICS.name
        )

        composeRule.setContent {
            var items by remember {
                mutableStateOf(
                    listOf(
                        ReviewableStatementItem(
                            id = "item-single",
                            title = "誠品生活",
                            amount = 980L,
                            transactionDate = "2026-05-10",
                            originalKind = StatementLineKind.SINGLE,
                            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
                            currentPeriod = 1,
                            totalPeriods = 1,
                            remainingPeriods = 1,
                            totalInstallmentAmount = 980L,
                            dailyCategory = DailyExpenseCategory.SHOPPING.name,
                            installmentCategory = InstallmentCategory.OTHER.name,
                            notes = "",
                            matchInfo = StatementMatchInfo.NewItem,
                            decision = StatementItemDecision.ADD_NEW
                        ),
                        ReviewableStatementItem(
                            id = "item-existing",
                            title = "MacBook Air 分期",
                            amount = 3_000L,
                            transactionDate = "2026-05-08",
                            originalKind = StatementLineKind.INSTALLMENT,
                            targetDestination = StatementTargetDestination.INSTALLMENT,
                            currentPeriod = 5,
                            totalPeriods = 12,
                            remainingPeriods = 7,
                            totalInstallmentAmount = 36_000L,
                            dailyCategory = DailyExpenseCategory.OTHER.name,
                            installmentCategory = InstallmentCategory.ELECTRONICS.name,
                            notes = "",
                            matchInfo = StatementMatchInfo.ExistingInstallment(
                                existing = existingInstallment,
                                suggestedRemainingPeriods = 7,
                                suggestedAmountPerPeriod = 3_000L
                            ),
                            decision = StatementItemDecision.SKIP
                        )
                    )
                )
            }

            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = StatementImportSessionState.ReviewReady(
                        fileName = "202605_dbs.pdf",
                        statementMonth = "2026-05",
                        bankResolution = StatementBankResolution(
                            detectedBankName = "星展銀行",
                            matchedExistingBank = null,
                            mode = StatementBankMode.CREATE_NEW,
                            selectedExistingBankName = "",
                            newBankName = "星展銀行",
                            statementClosingDay = 12,
                            paymentDueDay = 27
                        ),
                        items = items
                    ),
                    existingBanks = listOf(
                        BankSetting(id = "b1", bankName = "玉山銀行", statementClosingDay = 15, paymentDueDay = 28)
                    ),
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
                    onUpdateReviewItem = { id, transform ->
                        items = items.map { if (it.id == id) transform(it) else it }
                    },
                    onSwitchItemDestination = { id, dest ->
                        switchedDestination = dest
                        items = items.map { if (it.id == id) it.copy(targetDestination = dest) else it }
                    },
                    onConfirmCommit = { commitCalled = true },
                    onDismiss = {}
                )
            }
        }

        // 確認新銀行設定卡片與名稱輸入欄正常呈現
        composeRule.onNodeWithTag("statement_bank_resolution_card").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_new_bank_name_input").assertIsDisplayed()

        // 捲動至單筆項目並點擊「改轉分期」
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-single_dest_installment"))
        composeRule.onNodeWithTag("statement_item_item-single_dest_installment").performClick()
        assertEquals(StatementTargetDestination.INSTALLMENT, switchedDestination)

        // 捲動至既有項目，確認可點選「更新既有」
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-existing_decision_update_existing"))
        composeRule.onNodeWithTag("statement_item_item-existing_decision_update_existing").performClick()

        // 確認審核清單具備充足可視高度（未遭雙重 IME 推擠壓扁）
        val listBounds = composeRule.onNodeWithTag("statement_review_list")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(
            "Expected statement_review_list height to be generous, but was ${listBounds.height}",
            listBounds.height > 400f
        )

        // 確認底部寫入按鈕可點擊並觸發 commit
        composeRule.onNodeWithTag("statement_confirm_import_btn")
            .assertIsEnabled()
            .performClick()
        assertTrue(commitCalled)
    }

    @Test
    fun statementImportSheet_reviewScreen_togglesSettlementStatusAndRecalculatesRemainingPeriods() {
        composeRule.setContent {
            var status by remember { mutableStateOf(StatementSettlementStatus.PENDING_PAYMENT) }
            var isManual by remember { mutableStateOf(false) }
            var items by remember {
                mutableStateOf(
                    listOf(
                        ReviewableStatementItem(
                            id = "inst-last",
                            title = "Apple Store 最後一期",
                            amount = 3_000L,
                            transactionDate = "2026-12-05",
                            originalKind = StatementLineKind.INSTALLMENT,
                            targetDestination = StatementTargetDestination.INSTALLMENT,
                            currentPeriod = 12,
                            totalPeriods = 12,
                            remainingPeriods = 1,
                            totalInstallmentAmount = 36_000L,
                            dailyCategory = DailyExpenseCategory.OTHER.name,
                            installmentCategory = InstallmentCategory.ELECTRONICS.name,
                            notes = "",
                            matchInfo = StatementMatchInfo.NewItem,
                            decision = StatementItemDecision.ADD_NEW
                        )
                    )
                )
            }

            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = StatementImportSessionState.ReviewReady(
                        fileName = "202612_esun.pdf",
                        statementMonth = "2026-12",
                        bankResolution = StatementBankResolution(
                            detectedBankName = "玉山銀行",
                            matchedExistingBank = null,
                            mode = StatementBankMode.CREATE_NEW,
                            selectedExistingBankName = "",
                            newBankName = "玉山銀行",
                            statementClosingDay = 10,
                            paymentDueDay = 28
                        ),
                        items = items,
                        settlementStatus = status,
                        inferredDueDateIso = "2026-12-28",
                        isSettlementStatusManual = isManual
                    ),
                    existingBanks = emptyList(),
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
                    onUpdateSettlementStatus = { next ->
                        status = next
                        isManual = true
                        items = StatementReconciliationEngine.recalculateForSettlementStatus(items, next)
                    },
                    onUpdateReviewItem = { _, _ -> },
                    onSwitchItemDestination = { _, _ -> },
                    onConfirmCommit = {},
                    onDismiss = {}
                )
            }
        }

        // 預設顯示「本期未扣（含本期）」與自動判定繳款日提示，且 12/12 顯示剩 1 期
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_settlement_card"))
        composeRule.onNodeWithTag("statement_settlement_card").assertIsDisplayed()
        composeRule.onNodeWithText("2026-12-28", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_card_inst-last"))
        composeRule.onNodeWithText("第 12/12 期（剩 1 期）", substring = true).assertIsDisplayed()

        // 切換至「本期已扣（扣本期）」後，清單即時重算為剩 0 期
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_settlement_paid"))
        composeRule.onNodeWithTag("statement_settlement_paid").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_card_inst-last"))
        composeRule.onNodeWithText("第 12/12 期（剩 0 期）", substring = true).assertIsDisplayed()
    }

    @Test
    fun statementImportSheet_fourWayDestinations_supportsCharityAndMortgageValidation() {
        val existingLoan = MortgageLoan(
            id = "mtg-home",
            loanName = "板橋小窩房貸",
            bankName = "玉山銀行",
            principalAmount = 10_000_000L,
            totalMonths = 360,
            gracePeriodMonths = 0,
            repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
            initialAnnualRate = 2.185,
            startDate = "2024-05-01",
            paymentDay = 15
        )
        var commitClicked = false

        composeRule.setContent {
            var items by remember {
                mutableStateOf(
                    listOf(
                        ReviewableStatementItem(
                            id = "item-charity",
                            title = "家扶基金會定期定額",
                            amount = 1_000L,
                            transactionDate = "2026-05-10",
                            originalKind = StatementLineKind.CHARITY,
                            targetDestination = StatementTargetDestination.CHARITY,
                            currentPeriod = 1,
                            totalPeriods = 1,
                            remainingPeriods = 1,
                            totalInstallmentAmount = 1_000L,
                            dailyCategory = DailyExpenseCategory.OTHER.name,
                            installmentCategory = InstallmentCategory.OTHER.name,
                            notes = "",
                            matchInfo = StatementMatchInfo.NewItem,
                            decision = StatementItemDecision.ADD_NEW,
                            charityKind = CharityDonationKind.RECURRING,
                            charityFrequency = CharityDonationFrequency.MONTHLY,
                            charityPaymentMethod = CharityPaymentMethod.CREDIT_CARD,
                            charityDeductionDay = 10
                        ),
                        ReviewableStatementItem(
                            id = "item-new-mtg",
                            title = "新屋房貸本息扣款",
                            amount = 38_500L,
                            transactionDate = "2026-05-15",
                            originalKind = StatementLineKind.MORTGAGE,
                            targetDestination = StatementTargetDestination.MORTGAGE,
                            currentPeriod = 1,
                            totalPeriods = 1,
                            remainingPeriods = 1,
                            totalInstallmentAmount = 38_500L,
                            dailyCategory = DailyExpenseCategory.OTHER.name,
                            installmentCategory = InstallmentCategory.OTHER.name,
                            notes = "",
                            matchInfo = StatementMatchInfo.NewItem,
                            decision = StatementItemDecision.ADD_NEW,
                            mortgageTargetLoanId = null,
                            mortgagePeriod = 1,
                            mortgageActualPrincipal = 20_500L,
                            mortgageActualInterest = 18_000L,
                            mortgageNewLoanPrincipal = 0L,
                            mortgageNewTotalMonths = 360,
                            mortgageNewAnnualRate = 2.185
                        )
                    )
                )
            }

            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = StatementImportSessionState.ReviewReady(
                        fileName = "202605_mixed.pdf",
                        statementMonth = "2026-05",
                        bankResolution = StatementBankResolution(
                            detectedBankName = "玉山銀行",
                            matchedExistingBank = BankSetting(
                                id = "b1",
                                bankName = "玉山銀行",
                                statementClosingDay = 10,
                                paymentDueDay = 28
                            ),
                            mode = StatementBankMode.USE_EXISTING,
                            selectedExistingBankName = "玉山銀行",
                            newBankName = "玉山銀行",
                            statementClosingDay = 10,
                            paymentDueDay = 28
                        ),
                        items = items
                    ),
                    existingBanks = listOf(
                        BankSetting(id = "b1", bankName = "玉山銀行", statementClosingDay = 10, paymentDueDay = 28)
                    ),
                    existingCharities = listOf(
                        CharityDonation(
                            id = "ch-1",
                            organizationName = "兒福聯盟",
                            amount = 600L,
                            kind = CharityDonationKind.RECURRING,
                            frequency = CharityDonationFrequency.MONTHLY,
                            startDate = "2025-01-01"
                        )
                    ),
                    existingMortgages = listOf(existingLoan),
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
                    onUpdateReviewItem = { id, transform ->
                        items = items.map { if (it.id == id) transform(it) else it }
                    },
                    onSwitchItemDestination = { id, dest ->
                        items = items.map { if (it.id == id) it.copy(targetDestination = dest) else it }
                    },
                    onConfirmCommit = { commitClicked = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. 新建房貸尚未填寫原始貸款本金時，應顯示待補提示且鎖定確認匯入按鈕
        composeRule.onNodeWithTag("statement_incomplete_draft_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_confirm_import_btn").assertIsNotEnabled()

        // 2. 展開愛心卡片，驗證四向切換晶片與常態／單筆切換按鈕
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-charity_dest_charity"))
        composeRule.onNodeWithTag("statement_item_item-charity_dest_daily_expense").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_item_item-charity_dest_installment").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_item_item-charity_dest_charity").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_item_item-charity_dest_mortgage").assertIsDisplayed()

        composeRule.onNodeWithTag("statement_item_expand_item-charity").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-charity_charity_kind_one_time"))
        composeRule.onNodeWithTag("statement_item_item-charity_charity_kind_recurring").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_item_item-charity_charity_kind_one_time").performClick()
        composeRule.waitForIdle()

        // 3. 捲動至新建房貸卡片（因欄位未補齊已自動展開），填入核貸總本金後解鎖並成功觸發匯入
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-new-mtg_mtg_principal_input"))
        composeRule.onNodeWithTag("statement_item_item-new-mtg_mtg_principal_input")
            .performTextInput("10000000")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("statement_incomplete_draft_hint").assertDoesNotExist()

        // 4. 清空年利率或填寫無效值（0）必須立即亮紅並再次鎖定匯入按鈕，防止靜默退回預設值
        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-new-mtg_mtg_rate_input"))
        composeRule.onNodeWithTag("statement_item_item-new-mtg_mtg_rate_input")
            .performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statement_incomplete_draft_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_confirm_import_btn").assertIsNotEnabled()

        // 補回合法利率後恢復可匯入並觸發確認
        composeRule.onNodeWithTag("statement_item_item-new-mtg_mtg_rate_input")
            .performTextInput("2.185")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("statement_incomplete_draft_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("statement_confirm_import_btn")
            .assertIsEnabled()
            .performClick()
        assertTrue(commitClicked)
    }

    @Test
    fun statementImportSheet_learnedItemShowsBadgeAndTriggersForgetRule() {
        var forgottenItemId: String? = null
        composeRule.setContent {
            var items by remember {
                mutableStateOf(
                    listOf(
                        ReviewableStatementItem(
                            id = "item-learned",
                            title = "MacBook Air M4",
                            rawMerchantName = "PChome 線上購物 (02/12)",
                            amount = 3_000L,
                            transactionDate = "2026-06-05",
                            originalKind = StatementLineKind.INSTALLMENT,
                            targetDestination = StatementTargetDestination.INSTALLMENT,
                            currentPeriod = 2,
                            totalPeriods = 12,
                            remainingPeriods = 11,
                            totalInstallmentAmount = 36_000L,
                            dailyCategory = DailyExpenseCategory.OTHER.name,
                            installmentCategory = InstallmentCategory.ELECTRONICS.name,
                            notes = "",
                            matchInfo = StatementMatchInfo.NewItem,
                            decision = StatementItemDecision.ADD_NEW,
                            appliedRuleId = "rule_pchome_12",
                            appliedRuleReason = StatementRuleAppliedReason.LINKED_INSTALLMENT
                        )
                    )
                )
            }
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportSheet(
                    sessionState = StatementImportSessionState.ReviewReady(
                        fileName = "202606_cathay.pdf",
                        statementMonth = "2026-06",
                        bankResolution = StatementBankResolution(
                            detectedBankName = "國泰世華",
                            matchedExistingBank = null,
                            mode = StatementBankMode.CREATE_NEW,
                            selectedExistingBankName = "",
                            newBankName = "國泰世華",
                            statementClosingDay = 12,
                            paymentDueDay = 27
                        ),
                        items = items
                    ),
                    existingBanks = emptyList(),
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
                    onUpdateReviewItem = { _, _ -> },
                    onSwitchItemDestination = { _, _ -> },
                    onForgetItemRule = { id ->
                        forgottenItemId = id
                        items = items.map {
                            if (it.id == id) {
                                it.copy(
                                    title = it.rawMerchantName,
                                    appliedRuleId = null,
                                    appliedRuleReason = null,
                                    suppressLearning = true
                                )
                            } else it
                        }
                    },
                    onConfirmCommit = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("statement_review_list")
            .performScrollToNode(hasTestTag("statement_item_item-learned_forget_rule_btn"))
        composeRule.onNodeWithTag("statement_item_item-learned_learned_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_item_item-learned_learned_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_item_item-learned_forget_rule_btn")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("item-learned", forgottenItemId)
        composeRule.onNodeWithTag("statement_item_item-learned_learned_badge").assertDoesNotExist()
        composeRule.onNodeWithText("PChome 線上購物 (02/12)").assertIsDisplayed()
    }

    @Test
    fun statementImportIntroDialog_showsCapabilitiesTipsAndTriggersSelectPdfAndRulesManager() {
        var selectPdfClicks = 0
        var openRulesClicks = 0
        var dismissClicks = 0

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportIntroDialog(
                    learnedRuleCount = 5,
                    onSelectPdf = { selectPdfClicks++ },
                    onOpenRulesManager = { openRulesClicks++ },
                    onDismiss = { dismissClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("statement_intro_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("AI 智慧讀帳單").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_intro_ledger_badges").assertIsDisplayed()
        composeRule.onNodeWithText("日常小帳").assertIsDisplayed()
        composeRule.onNodeWithText("圓夢分期").assertIsDisplayed()
        composeRule.onNodeWithText("愛心公益").assertIsDisplayed()
        composeRule.onNodeWithText("築巢房貸").assertIsDisplayed()

        // 驗證加密 PDF 與外部 App 分享提示卡
        composeRule.onNodeWithTag("statement_intro_tips_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("密碼加密 PDF", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("信箱或銀行", substring = true).assertIsDisplayed()

        // 驗證已記憶規則數量快捷列並觸發管理面板回呼
        composeRule.onNodeWithTag("statement_intro_manage_rules_btn")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("已記憶 5 筆帳單規則").assertIsDisplayed()
        composeRule.onNodeWithTag("statement_intro_manage_rules_btn").performClick()
        assertEquals(1, openRulesClicks)

        // 驗證主按鈕「選擇 PDF 帳單」與次按鈕「取消」
        composeRule.onNodeWithTag("statement_intro_select_pdf_btn")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, selectPdfClicks)

        composeRule.onNodeWithTag("statement_intro_cancel_btn")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, dismissClicks)
    }

    @Test
    fun statementImportIntroDialog_showsEmptyRulesHintWhenZeroRules() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                StatementImportIntroDialog(
                    learnedRuleCount = 0,
                    onSelectPdf = {},
                    onOpenRulesManager = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("statement_intro_manage_rules_btn")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("尚未建立帳單記憶規則").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "en-w360dp-h740dp")
    fun statementImportIntroDialog_enLocaleNarrowWidth_handlesSingularPluralAndActions() {
        var ruleCount by mutableStateOf(1)
        var selectPdfClicks = 0
        var dismissClicks = 0

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                StatementImportIntroDialog(
                    learnedRuleCount = ruleCount,
                    onSelectPdf = { selectPdfClicks++ },
                    onOpenRulesManager = {},
                    onDismiss = { dismissClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        // 驗證英文單數（1 rule）
        composeRule.onNodeWithTag("statement_intro_manage_rules_btn")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("1 learned statement rule").assertIsDisplayed()

        // 切換至英文複數（3 rules）
        composeRule.runOnIdle { ruleCount = 3 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("3 learned statement rules").assertIsDisplayed()

        // 驗證 360dp 窄螢幕下英文主／次按鈕皆正常顯示且可點擊
        composeRule.onNodeWithTag("statement_intro_select_pdf_btn")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, selectPdfClicks)

        composeRule.onNodeWithTag("statement_intro_cancel_btn")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, dismissClicks)
    }

    @Test
    fun mainActivity_sharedPdfLaunchIntent_isNotRecapturedOnRotationOrRecentsRestore() {
        val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse("content://com.example.mail/bill.pdf"))
        }

        // 初次從外部 App 分享進入時應派發 PDF 解析
        assertTrue(MainActivity.shouldCaptureLaunchIntent(shareIntent, alreadyConsumed = false))

        // 消費完成後（模擬螢幕轉向重建 Activity）：不論 savedInstanceState 標記或 Intent 內建已消費旗標皆不得重開 PDF
        MainActivity.markLaunchIntentConsumed(shareIntent)
        assertFalse(MainActivity.shouldCaptureLaunchIntent(shareIntent, alreadyConsumed = true))
        assertFalse(MainActivity.shouldCaptureLaunchIntent(shareIntent, alreadyConsumed = false))

        // 自最近應用程式紀錄還原（FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY）不得重觸發舊分享
        val historyIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/pdf"
            flags = android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY
            putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse("content://com.example.mail/old_bill.pdf"))
        }
        assertFalse(MainActivity.shouldCaptureLaunchIntent(historyIntent, alreadyConsumed = false))

        // 後續再次由外部 App 分享全新 PDF（onNewIntent）應正常派發
        val secondShareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse("content://com.example.mail/bill_2.pdf"))
        }
        assertTrue(MainActivity.shouldCaptureLaunchIntent(secondShareIntent, alreadyConsumed = false))
    }

    @Test
    fun mainActivity_declaresSingleTaskAndDistinguishesLauncherVsExternalPdfIntents() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val activityInfo = context.packageManager.getActivityInfo(
            android.content.ComponentName(context, MainActivity::class.java),
            0
        )
        assertEquals(android.content.pm.ActivityInfo.LAUNCH_SINGLE_TASK, activityInfo.launchMode)

        // 桌面圖示喚醒既有 singleTask 視窗時（ACTION_MAIN）不得視為外部啟動荷載
        val launcherIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        assertFalse(MainActivity.hasActionableLaunchPayload(launcherIntent))

        // Gmail 透過 ACTION_VIEW 開啟 content:// PDF 應被辨識為有效外部荷載
        val gmailViewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(
                android.net.Uri.parse("content://com.google.android.gm.sapi/attachments/statement"),
                "application/pdf"
            )
        }
        assertTrue(MainActivity.hasActionableLaunchPayload(gmailViewIntent))

        // 僅透過 clipData 傳遞 content:// PDF 的 ACTION_VIEW 亦能安全擷取
        val clipViewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            type = "application/pdf"
            clipData = android.content.ClipData.newRawUri(
                "bill",
                android.net.Uri.parse("content://com.example.files/202612.pdf")
            )
        }
        assertTrue(MainActivity.hasActionableLaunchPayload(clipViewIntent))

        // 不安全的 file:// URI 必須拒絕
        val unsafeFileIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(android.net.Uri.parse("file:///sdcard/bill.pdf"), "application/pdf")
        }
        assertFalse(MainActivity.hasActionableLaunchPayload(unsafeFileIntent))
    }

    @Test
    fun bankStatementDetailContent_displaysAllRelatedItemsAndOnlyBadgesCycleOverride() {
        var editedInstallmentId: String? = null
        var editedExpenseId: String? = null
        val installment = InstallmentItem(
            id = "inst-esun-1",
            itemName = "iPad Pro 分期",
            bankName = "玉山銀行",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 6,
            amountPerPeriod = 3_000L,
            billingDay = 6,
            purchaseDate = "2026-06-01",
            category = InstallmentCategory.ELECTRONICS.name
        )
        // 11/30 在結帳日 21 下自然落點即為 2026-12，不應重複顯示「指定 2026-12 期」徽章
        val naturalExpense = io.github.bojiunwang.dreambar.domain.model.DailyExpense(
            id = "exp-esun-1",
            title = "11/30 晚餐刷卡",
            amount = 880L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            expenseDate = "2026-11-30",
            billingCycle = "2026-12"
        )
        // 11/20 自然落點為 2026-11，跨結帳日歸入 2026-12 時應顯示「指定 2026-12 期」徽章
        val overrideExpense = naturalExpense.copy(
            id = "exp-esun-2",
            title = "11/20 晚請款",
            amount = 650L,
            expenseDate = "2026-11-20",
            billingCycle = "2026-12"
        )
        // 獨立負數現金折抵（12/05 在結帳日 21 下自然落點即 2026-12，應顯示「折抵／回饋」徽章與 -NT$96）
        val rebateExpense = naturalExpense.copy(
            id = "exp-esun-3",
            title = "現金回饋折抵",
            amount = -96L,
            expenseDate = "2026-12-05",
            billingCycle = "2026-12"
        )
        val row = io.github.bojiunwang.dreambar.domain.model.BankSummaryRow(
            bankName = "玉山銀行",
            activeCount = 4,
            monthlyDue = 4_434L,
            remainingTotal = 18_000L,
            statementClosingDay = 21,
            paymentDueDay = 6,
            billingCycleLabel = "11/22–12/21",
            relatedInstallments = listOf(installment),
            relatedDailyExpenses = listOf(naturalExpense, overrideExpense, rebateExpense)
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                io.github.bojiunwang.dreambar.ui.components.BankStatementDetailContent(
                    row = row,
                    isEnglish = false,
                    includeDailyExpensesInDashboard = true,
                    onEditInstallment = { editedInstallmentId = it.id },
                    onEditDailyExpense = { editedExpenseId = it.id },
                    onOpenMortgage = {},
                    onOpenCharity = {},
                    onEnableDailyExpensesInDashboard = {},
                    onManageBanksClick = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bank_detail_installment_inst-esun-1")
            .assertIsDisplayed()
            .performClick()
        assertEquals("inst-esun-1", editedInstallmentId)

        composeRule.onNodeWithTag("bank_detail_daily_exp-esun-1")
            .assertIsDisplayed()
            .performClick()
        assertEquals("exp-esun-1", editedExpenseId)

        assertEquals(
            1,
            composeRule.onAllNodesWithText("指定 2026-12 期", useUnmergedTree = true).fetchSemanticsNodes().size
        )
        composeRule.onNodeWithTag("bank_detail_daily_exp-esun-3")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("-NT$96", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("折抵／回饋", useUnmergedTree = true).assertIsDisplayed()
    }
}

