package io.github.bojiunwang.dreambar

import android.app.Application
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementLine
import io.github.bojiunwang.dreambar.domain.model.PdfOpenResult
import io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage
import io.github.bojiunwang.dreambar.domain.model.StatementAiParser
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitSummary
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.ui.components.toStringRes
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementPdfPagePreview
import io.github.bojiunwang.dreambar.domain.model.StatementPdfReader
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.ui.viewmodel.StatementImportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/**
 * 檔案層級：Test / AI 辨識 PDF 信用卡帳單核心引擎與狀態機單元測試
 * 套用模式：Pure Unit Test + Fake Dependency Injection（隔離 PDF Renderer 與 Firebase AI）
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證 JSON 結構化反序列化能安全過濾退款負數列、千分位金額與格式異常，不中斷整份帳單解析。
 * 2. 驗證台灣銀行別名模糊配對、新銀行預填與建檔、既有分期／日常支出重複命中（預設略過）與單筆轉分期規則。
 * 3. 透過 Fake [StatementPdfReader] 與 [StatementAiParser] 完整驗證加密 PDF 解鎖、頁碼多選上限、
 *    AI 空結果退回重選頁碼而不必重輸密碼，以及關閉視窗釋放暫存 session 的狀態機轉換。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StatementImportEngineTest {

    @Test
    fun parsedStatementDocument_fromJsonString_parsesValidAndSkipsRefunds() {
        val rawJson = """
            {
              "bankName": "玉山商業銀行",
              "statementMonth": "2026-05",
              "statementClosingDay": 15,
              "paymentDueDay": 3,
              "warnings": ["第 3 頁為權益說明，無消費明細"],
              "items": [
                {
                  "merchantName": "星巴克台北站前門市",
                  "transactionDate": "2026-05-08",
                  "amount": "NT$165",
                  "kind": "SINGLE",
                  "suggestedDailyCategory": "FOOD",
                  "suggestedInstallmentCategory": "OTHER",
                  "rawLineNote": "一般消費"
                },
                {
                  "merchantName": "PCHOME 24H購物 分期 03/12",
                  "transactionDate": "2026-05-10",
                  "amount": "2,500",
                  "kind": "INSTALLMENT",
                  "currentPeriod": 3,
                  "totalPeriods": 12,
                  "totalInstallmentAmount": 30000,
                  "suggestedDailyCategory": "SHOPPING",
                  "suggestedInstallmentCategory": "ELECTRONICS",
                  "rawLineNote": "第 3/12 期"
                },
                {
                  "merchantName": "刷卡金回饋折抵",
                  "transactionDate": "2026-05-12",
                  "amount": -120,
                  "kind": "SINGLE"
                }
              ]
            }
        """.trimIndent()

        val parsed = ParsedStatementDocument.fromJsonString(rawJson)
        assertNotNull(parsed)
        assertEquals("玉山商業銀行", parsed!!.bankName)
        assertEquals("2026-05", parsed.statementMonth)
        assertEquals(15, parsed.statementClosingDay)
        assertEquals(3, parsed.paymentDueDay)
        assertEquals(1, parsed.warnings.size)
        // 負數退款折抵列必須自動略過，僅保留 2 筆正數明細
        assertEquals(2, parsed.items.size)
        assertEquals(StatementLineKind.SINGLE, parsed.items[0].kind)
        assertEquals(165L, parsed.items[0].amount)
        assertEquals(StatementLineKind.INSTALLMENT, parsed.items[1].kind)
        assertEquals(2500L, parsed.items[1].amount)
        assertEquals(3, parsed.items[1].currentPeriod)
        assertEquals(12, parsed.items[1].totalPeriods)
        assertEquals(30000L, parsed.items[1].totalInstallmentAmount)

        assertNull(ParsedStatementDocument.fromJsonString("not valid json"))
    }

    @Test
    fun bankFuzzyMatching_recognizesTaiwanBankAliasesAndPrefillsNewBank() {
        val existingBanks = listOf(
            BankSetting(id = "b1", bankName = "玉山銀行", statementClosingDay = 15, paymentDueDay = 28),
            BankSetting(id = "b2", bankName = "國泰世華", statementClosingDay = 5, paymentDueDay = 20)
        )

        assertTrue(StatementReconciliationEngine.isSameBank("玉山商業銀行信用卡", "玉山銀行"))
        assertTrue(StatementReconciliationEngine.isSameBank("國泰世華銀行 CUBE", "國泰"))
        assertTrue(StatementReconciliationEngine.isSameBank("CTBC 中國信託商業銀行", "中信"))
        assertFalse(StatementReconciliationEngine.isSameBank("台新銀行", "玉山銀行"))

        val matched = StatementReconciliationEngine.matchExistingBank("E.SUN 玉山商銀", existingBanks)
        assertEquals("玉山銀行", matched?.bankName)

        // 偵測到尚未設定的新銀行（台新銀行）時，預設進入 CREATE_NEW 並預填帳單偵測到的結帳日與繳款日
        val parsedNewBank = ParsedStatementDocument(
            bankName = "台新銀行",
            statementMonth = "2026-05",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "全聯福利中心",
                    transactionDate = "115/05/03",
                    amount = 640L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.GROCERIES.name
                )
            )
        )
        val (resolution, items) = StatementReconciliationEngine.reconcile(
            parsed = parsedNewBank,
            existingBanks = existingBanks,
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 5, 15)
        )

        assertEquals(StatementBankMode.CREATE_NEW, resolution.mode)
        assertNull(resolution.matchedExistingBank)
        assertEquals("台新銀行", resolution.newBankName)
        assertEquals(12, resolution.statementClosingDay)
        assertEquals(27, resolution.paymentDueDay)
        assertEquals(1, items.size)
        // 民國年 115/05/03 應正確轉換為 2026-05-03
        assertEquals("2026-05-03", items[0].transactionDate)
        assertEquals(StatementTargetDestination.DAILY_EXPENSE, items[0].targetDestination)
        assertEquals(StatementItemDecision.ADD_NEW, items[0].decision)
    }

    @Test
    fun reconciliation_matchesExistingInstallmentAndDailyExpenseAndDefaultsToSkip() {
        val existingBanks = listOf(
            BankSetting(id = "b1", bankName = "國泰世華", statementClosingDay = 10, paymentDueDay = 25)
        )
        val existingInstallment = InstallmentItem(
            id = "inst-1",
            itemName = "PChome 24h購物 筆電",
            bankName = "國泰世華",
            category = InstallmentCategory.ELECTRONICS.name,
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 10,
            amountPerPeriod = 3_000L,
            billingDay = 25,
            purchaseDate = "2026-03-05"
        )
        val existingDaily = DailyExpense(
            id = "daily-1",
            title = "星巴克",
            amount = 155L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "國泰世華",
            expenseDate = "2026-05-06"
        )

        val parsed = ParsedStatementDocument(
            bankName = "國泰世華商業銀行",
            statementMonth = "2026-05",
            statementClosingDay = 10,
            paymentDueDay = 25,
            items = listOf(
                // 命中既有分期（第 3/12 期 → 剩餘 9 期）
                ParsedStatementLine(
                    merchantName = "PCHOME 24H購物 筆電 03/12",
                    transactionDate = "2026-05-05",
                    amount = 3_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 3,
                    totalPeriods = 12,
                    totalInstallmentAmount = 36_000L,
                    suggestedInstallmentCategory = InstallmentCategory.ELECTRONICS.name
                ),
                // 命中既有日常消費
                ParsedStatementLine(
                    merchantName = "星巴克咖啡",
                    transactionDate = "2026-05-06",
                    amount = 155L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.FOOD.name
                ),
                // 同一天第二筆同金額星巴克（應判定為新項目，避免重複配對到同一筆既有紀錄）
                ParsedStatementLine(
                    merchantName = "星巴克咖啡",
                    transactionDate = "2026-05-06",
                    amount = 155L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.FOOD.name
                ),
                // 全新單筆刷卡
                ParsedStatementLine(
                    merchantName = "無印良品",
                    transactionDate = "05/09",
                    amount = 1_280L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.SHOPPING.name
                )
            )
        )

        val (bankResolution, items) = StatementReconciliationEngine.reconcile(
            parsed = parsed,
            existingBanks = existingBanks,
            existingInstallments = listOf(existingInstallment),
            existingDailyExpenses = listOf(existingDaily),
            today = LocalDate.of(2026, 5, 15)
        )

        assertEquals(StatementBankMode.USE_EXISTING, bankResolution.mode)
        assertEquals("國泰世華", bankResolution.effectiveBankName)
        assertEquals(4, items.size)

        // 第 1 筆命中既有分期：預設略過，且建議剩餘期數 = 12 - 3 = 9
        val instItem = items[0]
        assertTrue(instItem.matchInfo is StatementMatchInfo.ExistingInstallment)
        assertEquals(StatementItemDecision.SKIP, instItem.decision)
        assertEquals(9, (instItem.matchInfo as StatementMatchInfo.ExistingInstallment).suggestedRemainingPeriods)

        // 第 2 筆命中既有日常小帳：預設略過
        val dupDaily = items[1]
        assertTrue(dupDaily.matchInfo is StatementMatchInfo.ExistingDailyExpense)
        assertEquals(StatementItemDecision.SKIP, dupDaily.decision)

        // 第 3 筆同天第二杯星巴克：不可吃掉已配對的 daily-1，應為新項目
        val secondCoffee = items[2]
        assertEquals(StatementMatchInfo.NewItem, secondCoffee.matchInfo)
        assertEquals(StatementItemDecision.ADD_NEW, secondCoffee.decision)

        // 第 4 筆全新單筆刷卡：日期 05/09 套用帳單月份 2026-05 → 2026-05-09
        val muji = items[3]
        assertEquals("2026-05-09", muji.transactionDate)
        assertEquals(StatementTargetDestination.DAILY_EXPENSE, muji.targetDestination)
        assertEquals(StatementItemDecision.ADD_NEW, muji.decision)

        // 模擬使用者：將第 1 筆既有分期改為 UPDATE_EXISTING，並將第 4 筆無印良品改轉為 3 期圓夢分期
        val editedItems = items.mapIndexed { idx, item ->
            when (idx) {
                0 -> item.copy(decision = StatementItemDecision.UPDATE_EXISTING)
                3 -> item.copy(
                    targetDestination = StatementTargetDestination.INSTALLMENT,
                    totalPeriods = 3,
                    currentPeriod = 1,
                    remainingPeriods = 3,
                    totalInstallmentAmount = 3_840L
                )
                else -> item
            }
        }

        val commitRequest = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = bankResolution,
            items = editedItems,
            existingBanks = existingBanks
        )

        assertNull(commitRequest.newBankSetting)
        // 1 筆既有分期更新 + 1 筆單筆改轉新增分期 = 2 筆分期 upsert
        assertEquals(2, commitRequest.installmentUpserts.size)
        val updatedInst = commitRequest.installmentUpserts.first { !it.isNew }
        assertEquals("inst-1", updatedInst.item.id)
        assertEquals(9, updatedInst.item.remainingPeriods)

        val convertedInst = commitRequest.installmentUpserts.first { it.isNew }
        assertEquals("無印良品", convertedInst.item.itemName)
        assertEquals("國泰世華", convertedInst.item.bankName)
        assertEquals(3, convertedInst.item.totalPeriods)

        // 第 2 筆略過，第 3 筆新增日常小帳且自動歸戶信用卡 + 國泰世華
        assertEquals(1, commitRequest.dailyExpenseUpserts.size)
        assertEquals(DailyPaymentMethod.CREDIT_CARD, commitRequest.dailyExpenseUpserts[0].expense.paymentMethod)
        assertEquals("國泰世華", commitRequest.dailyExpenseUpserts[0].expense.bankName)
    }

    @Test
    fun buildCommitRequest_createsNewBankSettingWhenInCreateNewMode() {
        val parsed = ParsedStatementDocument(
            bankName = "富邦銀行",
            statementMonth = "2026-06",
            statementClosingDay = 18,
            paymentDueDay = 4,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "誠品書店",
                    transactionDate = "2026-06-02",
                    amount = 850L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.LEARNING.name
                )
            )
        )
        val (resolution, items) = StatementReconciliationEngine.reconcile(
            parsed = parsed,
            existingBanks = emptyList(),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList()
        )

        val request = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = resolution,
            items = items,
            existingBanks = emptyList()
        )

        assertNotNull(request.newBankSetting)
        assertEquals("富邦銀行", request.newBankSetting?.bankName)
        assertEquals(18, request.newBankSetting?.statementClosingDay)
        assertEquals(4, request.newBankSetting?.paymentDueDay)
        assertEquals(1, request.dailyExpenseUpserts.size)
        assertEquals("富邦銀行", request.dailyExpenseUpserts[0].expense.bankName)
    }

    @Test
    fun statementImportViewModel_handlesPasswordUnlockPageCapAndReviewTransitions() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val fakeReader = FakeStatementPdfReader(
                requiredPassword = "A123456789",
                pageCount = 10
            )
            val fakeParser = FakeStatementAiParser(
                result = ParsedStatementDocument(
                    bankName = "星展銀行",
                    statementMonth = "2026-05",
                    statementClosingDay = 8,
                    paymentDueDay = 23,
                    items = listOf(
                        ParsedStatementLine(
                            merchantName = "全家便利商店",
                            transactionDate = "2026-05-04",
                            amount = 120L,
                            kind = StatementLineKind.SINGLE,
                            suggestedDailyCategory = DailyExpenseCategory.FOOD.name
                        )
                    )
                )
            )
            val app: Application = RuntimeEnvironment.getApplication()
            val vm = StatementImportViewModel(
                application = app,
                pdfReader = fakeReader,
                aiParser = fakeParser
            )

            // 1. 開啟受密碼保護的 PDF → 進入 PasswordRequired
            vm.openPdfUri(Uri.parse("content://test/statement.pdf"))
            advanceUntilIdle()
            val lockedState = vm.sessionState.value as? StatementImportSessionState.PasswordRequired
            assertNotNull(lockedState)
            assertFalse(lockedState!!.isWrongPassword)

            // 2. 輸入錯誤密碼 → 停留於 PasswordRequired 且標記 isWrongPassword = true
            vm.submitPassword("WRONG")
            advanceUntilIdle()
            val wrongPwdState = vm.sessionState.value as? StatementImportSessionState.PasswordRequired
            assertNotNull(wrongPwdState)
            assertTrue(wrongPwdState!!.isWrongPassword)

            // 3. 輸入正確密碼 → 解鎖進入頁碼多選，預設勾選上限為 MAX_SELECTABLE_PAGES (8) 頁
            vm.submitPassword("A123456789")
            advanceUntilIdle()
            val pageState = vm.sessionState.value as? StatementImportSessionState.PageSelection
            assertNotNull(pageState)
            assertEquals(10, pageState!!.pageCount)
            assertEquals(StatementReconciliationEngine.MAX_SELECTABLE_PAGES, pageState.selectedPages.size)

            // 超過上限時不可再加選第 9 頁
            vm.togglePageSelection(8)
            assertEquals(StatementReconciliationEngine.MAX_SELECTABLE_PAGES, (vm.sessionState.value as StatementImportSessionState.PageSelection).selectedPages.size)

            // 取消全選後單獨勾選第 2 頁
            vm.toggleSelectAllPages()
            assertTrue((vm.sessionState.value as StatementImportSessionState.PageSelection).selectedPages.isEmpty())
            vm.togglePageSelection(1)
            assertEquals(setOf(1), (vm.sessionState.value as StatementImportSessionState.PageSelection).selectedPages)

            // 4. 啟動 AI 辨識 → 進入 ReviewReady
            vm.analyzeSelectedPages(
                existingBanks = emptyList(),
                existingInstallments = emptyList(),
                existingDailyExpenses = emptyList(),
                customDailyCategories = emptyList(),
                customInstallmentCategories = emptyList(),
                isEnglish = false
            )
            advanceUntilIdle()
            val reviewState = vm.sessionState.value as? StatementImportSessionState.ReviewReady
            assertNotNull(reviewState)
            assertEquals(1, reviewState!!.items.size)
            assertEquals(StatementTargetDestination.DAILY_EXPENSE, reviewState.items[0].targetDestination)

            // 5. 將單筆切換為圓夢分期並準備寫入請求
            val itemId = reviewState.items[0].id
            vm.switchItemDestination(itemId, StatementTargetDestination.INSTALLMENT)
            val updatedReview = vm.sessionState.value as StatementImportSessionState.ReviewReady
            assertEquals(StatementTargetDestination.INSTALLMENT, updatedReview.items[0].targetDestination)

            // 6. 驗證可無痛退回頁碼選擇（免重輸密碼），再關閉清除 session
            vm.returnToPageSelection()
            assertTrue(vm.sessionState.value is StatementImportSessionState.PageSelection)
            vm.dismissSession()
            assertEquals(StatementImportSessionState.Idle, vm.sessionState.value)
            assertTrue(fakeReader.clearedCount > 0)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun commitSuccessToastStrings_formatSummaryCountsAndBankNameAcrossLocales() {
        val summary = StatementImportCommitSummary(
            createdBankName = "星展銀行",
            addedInstallments = 1,
            updatedInstallments = 2,
            addedDailyExpenses = 3,
            updatedDailyExpenses = 4
        )
        assertEquals(4, summary.totalAddedItems)
        assertEquals(6, summary.totalUpdatedItems)
        assertEquals(10, summary.totalWrittenItems)

        val baseContext = RuntimeEnvironment.getApplication()
        listOf(Locale.TRADITIONAL_CHINESE, Locale.ENGLISH).forEach { locale ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(locale)
            }
            val localized = baseContext.createConfigurationContext(config)
            val withoutBank = localized.getString(
                R.string.statement_commit_success_toast,
                summary.totalAddedItems,
                summary.totalUpdatedItems
            )
            val withBank = localized.getString(
                R.string.statement_commit_success_with_bank_toast,
                summary.createdBankName,
                summary.totalAddedItems,
                summary.totalUpdatedItems
            )
            assertTrue(withoutBank.contains("4") && withoutBank.contains("6"))
            assertTrue(withBank.contains("星展銀行") && withBank.contains("4") && withBank.contains("6"))
        }
    }

    @Test
    fun statementImportErrorReasons_resolveNonBlankLocalizedStrings() {
        val baseContext = RuntimeEnvironment.getApplication()
        listOf(Locale.TRADITIONAL_CHINESE, Locale.ENGLISH).forEach { locale ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(locale)
            }
            val localized = baseContext.createConfigurationContext(config)
            StatementImportErrorReason.entries.forEach { reason ->
                val text = localized.getString(reason.toStringRes())
                assertTrue("Reason $reason in $locale should not be blank", text.isNotBlank())
            }
        }
    }

    private class FakeStatementPdfReader(
        private val requiredPassword: String?,
        private val pageCount: Int
    ) : StatementPdfReader {
        var clearedCount = 0

        override suspend fun loadDocumentFromUri(uri: Uri): PdfOpenResult {
            return if (requiredPassword != null) {
                PdfOpenResult.PasswordRequired(fileName = "202605_statement.pdf", wrongPasswordAttempt = false)
            } else {
                PdfOpenResult.Opened(
                    fileName = "202605_statement.pdf",
                    pageCount = pageCount,
                    thumbnails = buildThumbnails()
                )
            }
        }

        override suspend fun unlockWithPassword(password: String): PdfOpenResult {
            return if (password == requiredPassword) {
                PdfOpenResult.Opened(
                    fileName = "202605_statement.pdf",
                    pageCount = pageCount,
                    thumbnails = buildThumbnails()
                )
            } else {
                PdfOpenResult.PasswordRequired(fileName = "202605_statement.pdf", wrongPasswordAttempt = true)
            }
        }

        override suspend fun renderPagesForAi(pageIndices: List<Int>): List<RenderedStatementPage> {
            return pageIndices.map { idx ->
                RenderedStatementPage(
                    pageIndex = idx,
                    bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888),
                    extractedTextHint = "Page ${idx + 1} mock text"
                )
            }
        }

        override fun clearSession() {
            clearedCount += 1
        }

        private fun buildThumbnails(): List<StatementPdfPagePreview> = (0 until pageCount).map { idx ->
            StatementPdfPagePreview(pageIndex = idx, widthPx = 100, heightPx = 140, thumbnail = null)
        }
    }

    private class FakeStatementAiParser(
        private val result: ParsedStatementDocument
    ) : StatementAiParser {
        override suspend fun parseStatementPages(
            pages: List<RenderedStatementPage>,
            knownBanks: List<String>,
            customDailyCategories: List<String>,
            customInstallmentCategories: List<String>,
            isEnglish: Boolean
        ): ParsedStatementDocument = result
    }
}
