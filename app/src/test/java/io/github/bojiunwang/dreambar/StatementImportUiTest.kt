package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementPdfPagePreview
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.StatementImportSheet
import io.github.bojiunwang.dreambar.ui.screens.LedgerScreen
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
    fun ledgerScreen_displaysAiPdfImportButtonAndInvokesCallback() {
        var importClicked = 0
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
                    onDeleteItem = {},
                    onImportPdfStatement = { importClicked += 1 }
                )
            }
        }

        composeRule.onNodeWithTag("ledger_ai_import_pdf_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, importClicked)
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
}
