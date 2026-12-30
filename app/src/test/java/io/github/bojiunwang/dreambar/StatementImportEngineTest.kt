package io.github.bojiunwang.dreambar

import android.app.Application
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CelebrationMode
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityPauseInterval
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePaymentOverride
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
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
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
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
        // 負數現金回饋／折抵列改為保留為 SINGLE 供對帳引擎配對或入帳（上期繳款由對帳引擎排除）
        assertEquals(3, parsed.items.size)
        assertEquals(StatementLineKind.SINGLE, parsed.items[0].kind)
        assertEquals(165L, parsed.items[0].amount)
        assertEquals(StatementLineKind.INSTALLMENT, parsed.items[1].kind)
        assertEquals(2500L, parsed.items[1].amount)
        assertEquals(3, parsed.items[1].currentPeriod)
        assertEquals(12, parsed.items[1].totalPeriods)
        assertEquals(30000L, parsed.items[1].totalInstallmentAmount)
        assertEquals(StatementLineKind.SINGLE, parsed.items[2].kind)
        assertEquals(-120L, parsed.items[2].amount)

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

        // 第 1 筆命中既有分期：2026-05-15 早於扣款日 2026-05-25（自動判定為本期未扣），預設略過，建議剩餘期數 = 12 - 3 + 1 = 10
        val instItem = items[0]
        assertTrue(instItem.matchInfo is StatementMatchInfo.ExistingInstallment)
        assertEquals(StatementItemDecision.SKIP, instItem.decision)
        assertEquals(10, instItem.remainingPeriods)
        assertEquals(10, (instItem.matchInfo as StatementMatchInfo.ExistingInstallment).suggestedRemainingPeriods)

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
            existingBanks = existingBanks,
            today = LocalDate.of(2026, 5, 15),
            statementMonth = "2026-05",
            settlementStatus = StatementSettlementStatus.PENDING_PAYMENT
        )

        assertNull(commitRequest.newBankSetting)
        // 1 筆既有分期更新 + 1 筆單筆改轉新增分期 = 2 筆分期 upsert
        assertEquals(2, commitRequest.installmentUpserts.size)
        val updatedInst = commitRequest.installmentUpserts.first { !it.isNew }
        assertEquals("inst-1", updatedInst.item.id)
        assertEquals(10, updatedInst.item.remainingPeriods)
        assertEquals("2026-04", updatedInst.item.lastAutoSettledCycle)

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
    fun settlementInference_beforeDueDateIncludesCurrentPeriodAndAutoSettlesOnDueDate() {
        val bank = BankSetting(
            id = "b-esun",
            bankName = "玉山銀行",
            statementClosingDay = 10,
            paymentDueDay = 28
        )
        val parsed = ParsedStatementDocument(
            bankName = "玉山商業銀行",
            statementMonth = "2026-12",
            statementClosingDay = 10,
            paymentDueDay = 28,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "Apple Store 分期 12/12",
                    transactionDate = "2026-12-01",
                    amount = 3_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 12,
                    totalPeriods = 12,
                    totalInstallmentAmount = 36_000L,
                    suggestedInstallmentCategory = InstallmentCategory.ELECTRONICS.name
                ),
                ParsedStatementLine(
                    merchantName = "Dyson 吹風機 05/12",
                    transactionDate = "2026-12-02",
                    amount = 1_500L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 5,
                    totalPeriods = 12,
                    totalInstallmentAmount = 18_000L,
                    suggestedInstallmentCategory = InstallmentCategory.OTHER.name
                )
            )
        )

        // 剛出帳匯入（2026-12-12 早於扣款日 2026-12-28）→ 自動判定「本期未扣」，12/12 剩 1 期、5/12 剩 8 期
        val importDate = LocalDate.of(2026, 12, 12)
        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = importDate
        )

        assertEquals(StatementSettlementStatus.PENDING_PAYMENT, reconciled.settlementStatus)
        assertEquals(LocalDate.of(2026, 12, 28), reconciled.inferredDueDate)
        assertEquals(1, reconciled.items[0].remainingPeriods)
        assertEquals(8, reconciled.items[1].remainingPeriods)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = reconciled.bankResolution,
            items = reconciled.items,
            existingBanks = listOf(bank),
            today = importDate,
            statementMonth = parsed.statementMonth,
            settlementStatus = reconciled.settlementStatus
        )
        val savedItems = commit.installmentUpserts.map { it.item }
        assertEquals(2, savedItems.size)
        assertTrue(savedItems.all { it.lastAutoSettledCycle == "2026-11" })

        // 扣款日前開啟 App（2026-12-22）：不應提早扣期
        val beforeDueEval = AutoSettlementEngine.evaluate(
            items = savedItems,
            bankSettings = listOf(bank),
            today = LocalDate.of(2026, 12, 22)
        )
        assertTrue(beforeDueEval.updatedItems.isEmpty())

        // 到達銀行扣款日當天（2026-12-28）：準時扣減這 1 期，12/12 歸零並觸發 PAID_OFF 慶祝、5/12 變剩 7 期
        val onDueEval = AutoSettlementEngine.evaluate(
            items = savedItems,
            bankSettings = listOf(bank),
            today = LocalDate.of(2026, 12, 28)
        )
        assertEquals(2, onDueEval.updatedItems.size)
        val settledLastPeriod = onDueEval.updatedItems.first { it.itemName.contains("Apple") }
        val settledMidPeriod = onDueEval.updatedItems.first { it.itemName.contains("Dyson") }
        assertEquals(0, settledLastPeriod.remainingPeriods)
        assertEquals("2026-12", settledLastPeriod.lastAutoSettledCycle)
        assertEquals(7, settledMidPeriod.remainingPeriods)
        assertEquals("2026-12", settledMidPeriod.lastAutoSettledCycle)
        assertEquals(
            CelebrationMode.PAID_OFF,
            onDueEval.celebrationEvents.first { it.itemName.contains("Apple") }.mode
        )
        assertEquals(
            CelebrationMode.SINGLE_PERIOD,
            onDueEval.celebrationEvents.first { it.itemName.contains("Dyson") }.mode
        )
    }

    @Test
    fun settlementInference_crossMonthDueDateAndEarlyPaidPreventDoubleDeduction() {
        // 跨月繳款銀行：每月 20 日結帳、次月 5 日扣款
        val crossMonthBank = BankSetting(
            id = "b-cross",
            bankName = "富邦銀行",
            statementClosingDay = 20,
            paymentDueDay = 5
        )
        val parsed = ParsedStatementDocument(
            bankName = "台北富邦",
            statementMonth = "115/11", // 民國 115 年 11 月帳單 → 2026-11，跨月扣款日為 2026-12-05
            statementClosingDay = 20,
            paymentDueDay = 5,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "Sony 耳機 12/12",
                    transactionDate = "115/11/10",
                    amount = 1_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 12,
                    totalPeriods = 12
                ),
                ParsedStatementLine(
                    merchantName = "iPad Air 05/12",
                    transactionDate = "115/11/12",
                    amount = 2_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 5,
                    totalPeriods = 12
                )
            )
        )

        // 12/04 尚未到達 12/05 扣款日 → 自動判定 PENDING_PAYMENT
        val beforeDue = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(crossMonthBank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 4)
        )
        assertEquals(LocalDate.of(2026, 12, 5), beforeDue.inferredDueDate)
        assertEquals(StatementSettlementStatus.PENDING_PAYMENT, beforeDue.settlementStatus)
        assertEquals(1, beforeDue.items[0].remainingPeriods)
        assertEquals(8, beforeDue.items[1].remainingPeriods)

        // 12/05 扣款日當天匯入 → 自動判定 PAID（12/12 剩 0 期、5/12 剩 7 期）
        val onDue = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(crossMonthBank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 5)
        )
        assertEquals(StatementSettlementStatus.PAID, onDue.settlementStatus)
        assertEquals(0, onDue.items[0].remainingPeriods)
        assertEquals(7, onDue.items[1].remainingPeriods)

        // 提早繳款情境：12/01 手動切換為「本期已扣」，重算為 0 期與 7 期，寫入後於 12/05 絕不重複扣第 2 次
        val toggledPaidItems = StatementReconciliationEngine.recalculateForSettlementStatus(
            currentItems = beforeDue.items,
            settlementStatus = StatementSettlementStatus.PAID
        )
        assertEquals(0, toggledPaidItems[0].remainingPeriods)
        assertEquals(7, toggledPaidItems[1].remainingPeriods)

        val earlyPaidCommit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = beforeDue.bankResolution,
            items = toggledPaidItems,
            existingBanks = listOf(crossMonthBank),
            today = LocalDate.of(2026, 12, 1),
            statementMonth = parsed.statementMonth,
            settlementStatus = StatementSettlementStatus.PAID
        )
        val midItem = earlyPaidCommit.installmentUpserts.map { it.item }.first { it.itemName.contains("iPad") }
        assertEquals(7, midItem.remainingPeriods)
        assertEquals("2026-12", midItem.lastAutoSettledCycle)

        // 12/05 扣款日當天不重複扣期
        val sameCycleEval = AutoSettlementEngine.evaluate(
            items = listOf(midItem),
            bankSettings = listOf(crossMonthBank),
            today = LocalDate.of(2026, 12, 5)
        )
        assertTrue(sameCycleEval.updatedItems.isEmpty())

        // 次月 2027-01-05 扣款日正常推進 1 期（7 -> 6）
        val nextCycleEval = AutoSettlementEngine.evaluate(
            items = listOf(midItem),
            bankSettings = listOf(crossMonthBank),
            today = LocalDate.of(2027, 1, 5)
        )
        assertEquals(1, nextCycleEval.updatedItems.size)
        assertEquals(6, nextCycleEval.updatedItems[0].remainingPeriods)
        assertEquals("2027-01", nextCycleEval.updatedItems[0].lastAutoSettledCycle)
    }

    @Test
    fun settlementInference_historicalStatementDoesNotOverDeductOnImportDay() {
        val bank = BankSetting(
            id = "b-hist",
            bankName = "玉山銀行",
            statementClosingDay = 10,
            paymentDueDay = 25
        )
        val parsed = ParsedStatementDocument(
            bankName = "玉山銀行",
            statementMonth = "2026-10",
            statementClosingDay = 10,
            paymentDueDay = 25,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "冷氣分期 04/12",
                    transactionDate = "2026-10-03",
                    amount = 2_500L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 4,
                    totalPeriods = 12
                )
            )
        )

        val importToday = LocalDate.of(2026, 12, 22)
        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = importToday
        )
        assertEquals(StatementSettlementStatus.PAID, reconciled.settlementStatus)
        assertEquals(8, reconciled.items[0].remainingPeriods)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = reconciled.bankResolution,
            items = reconciled.items,
            existingBanks = listOf(bank),
            today = importToday,
            statementMonth = parsed.statementMonth,
            settlementStatus = reconciled.settlementStatus
        )
        val saved = commit.installmentUpserts.single().item
        // 以今日最近已過繳款月 2026-11 為下限，避免補匯舊帳單後隔天瞬間多扣 2 期
        assertEquals("2026-11", saved.lastAutoSettledCycle)

        val immediateEval = AutoSettlementEngine.evaluate(
            items = listOf(saved),
            bankSettings = listOf(bank),
            today = importToday
        )
        assertTrue(immediateEval.updatedItems.isEmpty())
    }

    @Test
    fun statementImportViewModel_togglesSettlementStatusAndRecalculatesPeriods() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val futureMonth = LocalDate.now().plusMonths(1)
            val futureMonthStr = "%04d-%02d".format(futureMonth.year, futureMonth.monthValue)
            val fakeReader = FakeStatementPdfReader(requiredPassword = null, pageCount = 1)
            val fakeParser = FakeStatementAiParser(
                result = ParsedStatementDocument(
                    bankName = "玉山銀行",
                    statementMonth = futureMonthStr,
                    statementClosingDay = 10,
                    paymentDueDay = 25,
                    items = listOf(
                        ParsedStatementLine(
                            merchantName = "MacBook 12/12",
                            transactionDate = futureMonth.withDayOfMonth(5).toString(),
                            amount = 3_500L,
                            kind = StatementLineKind.INSTALLMENT,
                            currentPeriod = 12,
                            totalPeriods = 12,
                            totalInstallmentAmount = 42_000L
                        ),
                        ParsedStatementLine(
                            merchantName = "藍瓶咖啡",
                            transactionDate = futureMonth.withDayOfMonth(6).toString(),
                            amount = 180L,
                            kind = StatementLineKind.SINGLE
                        )
                    )
                )
            )
            val app: Application = RuntimeEnvironment.getApplication()
            val vm = StatementImportViewModel(app, fakeReader, fakeParser)

            vm.openPdfUri(Uri.parse("content://test/future_statement.pdf"))
            advanceUntilIdle()
            vm.analyzeSelectedPages(
                existingBanks = emptyList(),
                existingInstallments = emptyList(),
                existingDailyExpenses = emptyList(),
                customDailyCategories = emptyList(),
                customInstallmentCategories = emptyList(),
                isEnglish = false
            )
            advanceUntilIdle()

            // 未來繳款日自動判定為「本期未扣」，12/12 剩 1 期
            val initial = vm.sessionState.value as StatementImportSessionState.ReviewReady
            assertEquals(StatementSettlementStatus.PENDING_PAYMENT, initial.settlementStatus)
            assertFalse(initial.isSettlementStatusManual)
            assertEquals(1, initial.items[0].remainingPeriods)

            // 切換為「本期已扣」→ 一鍵重算 12/12 為 0 期
            vm.updateSettlementStatus(StatementSettlementStatus.PAID)
            val afterPaid = vm.sessionState.value as StatementImportSessionState.ReviewReady
            assertEquals(StatementSettlementStatus.PAID, afterPaid.settlementStatus)
            assertTrue(afterPaid.isSettlementStatusManual)
            assertEquals(0, afterPaid.items[0].remainingPeriods)

            // 再切回「本期未扣」→ 恢復為 1 期，且將單筆改轉分期亦遵循本期未扣規則（1/1 剩 1 期）
            vm.updateSettlementStatus(StatementSettlementStatus.PENDING_PAYMENT)
            val afterPending = vm.sessionState.value as StatementImportSessionState.ReviewReady
            assertEquals(1, afterPending.items[0].remainingPeriods)

            vm.switchItemDestination(afterPending.items[1].id, StatementTargetDestination.INSTALLMENT)
            val afterConvert = vm.sessionState.value as StatementImportSessionState.ReviewReady
            assertEquals(1, afterConvert.items[1].remainingPeriods)
        } finally {
            Dispatchers.resetMain()
        }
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

    @Test
    fun parsedStatementDocument_fromJsonString_parsesCharityAndMortgageNoticeBreakdown() {
        val rawJson = """
            {
              "bankName": "玉山商業銀行",
              "statementMonth": "2026-05",
              "statementClosingDay": 10,
              "paymentDueDay": 15,
              "warnings": [],
              "items": [
                {
                  "merchantName": "台灣世界展望會 定期定額",
                  "transactionDate": "2026-05-05",
                  "amount": "1,000",
                  "kind": "CHARITY",
                  "suggestedCharityKind": "RECURRING",
                  "rawLineNote": "愛心公益捐款"
                },
                {
                  "merchantName": "房屋貸款扣款通知",
                  "transactionDate": "2026-05-15",
                  "kind": "MORTGAGE",
                  "mortgagePrincipal": "20,500",
                  "mortgageInterest": "18,000",
                  "mortgageEndingPrincipal": "9,520,000",
                  "mortgageAnnualRate": 2.185,
                  "rawLineNote": "房貸本息扣款"
                }
              ]
            }
        """.trimIndent()

        val parsed = ParsedStatementDocument.fromJsonString(rawJson)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.items.size)

        val charity = parsed.items[0]
        assertEquals(StatementLineKind.CHARITY, charity.kind)
        assertEquals(CharityDonationKind.RECURRING, charity.suggestedCharityKind)
        assertEquals(1_000L, charity.amount)

        val mortgage = parsed.items[1]
        assertEquals(StatementLineKind.MORTGAGE, mortgage.kind)
        // 未顯式提供 amount 時，應由 mortgagePrincipal + mortgageInterest 自動加總
        assertEquals(38_500L, mortgage.amount)
        assertEquals(20_500L, mortgage.mortgagePrincipal)
        assertEquals(18_000L, mortgage.mortgageInterest)
        assertEquals(9_520_000L, mortgage.mortgageEndingPrincipal)
        assertEquals(2.185, mortgage.mortgageAnnualRate!!, 0.0001)
    }

    @Test
    fun fourWayReconciliation_classifiesV1SingleLinesAndExtractsMortgagePiFallback() {
        val parsedFromV1 = ParsedStatementDocument(
            bankName = "國泰世華",
            statementMonth = "2026-05",
            statementClosingDay = null,
            paymentDueDay = 15,
            rawExtractedTextHint = "房屋貸款扣款通知單 扣款日期 2026/05/15 償還本金 NT$21,300 繳納利息 NT$17,200 貸款餘額 NT$9,400,000",
            items = listOf(
                // 模擬線上 v1 模板把慈善捐款與房貸都先回傳為 SINGLE
                ParsedStatementLine(
                    merchantName = "財團法人家扶基金會",
                    transactionDate = "2026-05-08",
                    amount = 1_200L,
                    kind = StatementLineKind.SINGLE
                ),
                ParsedStatementLine(
                    merchantName = "國泰世華房屋貸款本息扣款",
                    transactionDate = "2026-05-15",
                    amount = 38_500L,
                    kind = StatementLineKind.SINGLE
                )
            )
        )

        val details = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsedFromV1,
            existingBanks = emptyList(),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            existingCharities = emptyList(),
            existingMortgages = emptyList(),
            today = LocalDate.of(2026, 5, 16)
        )

        assertEquals(2, details.items.size)
        assertEquals(StatementTargetDestination.CHARITY, details.items[0].targetDestination)
        assertEquals(StatementTargetDestination.MORTGAGE, details.items[1].targetDestination)
        // 正則備援應成功從 rawExtractedTextHint 拆出本金、利息與剩餘本金
        assertEquals(21_300L, details.items[1].mortgageActualPrincipal)
        assertEquals(17_200L, details.items[1].mortgageActualInterest)
        assertEquals(9_400_000L, details.items[1].mortgageEndingPrincipal)
    }

    @Test
    fun charityReconciliation_skipsExactMatchAndAppendsHistoryPreservingBaselineAndPauses() {
        val sameCharity = CharityDonation(
            id = "ch-same",
            organizationName = "兒福聯盟",
            amount = 600L,
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            deductionDay = 10,
            startDate = "2025-01-10"
        )
        val changedCharity = CharityDonation(
            id = "ch-changed",
            organizationName = "台灣世界展望會",
            amount = 1_000L,
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            deductionDay = 15,
            startDate = "2025-01-15",
            amountHistory = emptyList(),
            pauseIntervals = listOf(CharityPauseInterval(pausedFrom = "2025-08-01", resumedAt = "2025-10-01"))
        )

        val parsed = ParsedStatementDocument(
            bankName = "玉山銀行",
            statementMonth = "2026-05",
            statementClosingDay = 10,
            paymentDueDay = 25,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "兒福聯盟捐款",
                    transactionDate = "2026-05-10",
                    amount = 600L,
                    kind = StatementLineKind.CHARITY
                ),
                ParsedStatementLine(
                    merchantName = "台灣世界展望會 認養",
                    transactionDate = "2026-05-15",
                    amount = 1_500L,
                    kind = StatementLineKind.CHARITY
                ),
                ParsedStatementLine(
                    merchantName = "花蓮賑災公益專案",
                    transactionDate = "2026-05-20",
                    amount = 2_000L,
                    kind = StatementLineKind.CHARITY,
                    suggestedCharityKind = CharityDonationKind.ONE_TIME
                )
            )
        )

        val details = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = emptyList(),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            existingCharities = listOf(sameCharity, changedCharity),
            existingMortgages = emptyList(),
            today = LocalDate.of(2026, 5, 22)
        )

        // 1. 同額既有捐款 → 預設 SKIP 防重複
        assertTrue(details.items[0].matchInfo is StatementMatchInfo.ExistingCharity)
        assertEquals(StatementItemDecision.SKIP, details.items[0].decision)

        // 2. 常態捐款調額（1000 → 1500）→ 預設 UPDATE_EXISTING
        val changedMatch = details.items[1].matchInfo as StatementMatchInfo.ExistingCharity
        assertTrue(changedMatch.amountChanged)
        assertEquals(StatementItemDecision.UPDATE_EXISTING, details.items[1].decision)

        // 3. 新單筆公益捐款 → ADD_NEW 且為 ONE_TIME
        assertEquals(StatementMatchInfo.NewItem, details.items[2].matchInfo)
        assertEquals(StatementItemDecision.ADD_NEW, details.items[2].decision)
        assertEquals(CharityDonationKind.ONE_TIME, details.items[2].charityKind)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = details.bankResolution,
            items = details.items,
            existingBanks = emptyList(),
            existingCharities = listOf(sameCharity, changedCharity),
            today = LocalDate.of(2026, 5, 22)
        )

        assertEquals(2, commit.charityUpserts.size)
        val updated = commit.charityUpserts.first { !it.isNew }.donation
        assertEquals("ch-changed", updated.id)
        assertEquals(1_500L, updated.amount)
        // 原本 amountHistory 為空時，必須補種起始月 2025-01 = 1000 與新調額月 2026-05 = 1500，且完整保留暫停區間
        assertEquals(2, updated.amountHistory.size)
        assertEquals("2025-01", updated.amountHistory[0].effectiveYearMonth)
        assertEquals(1_000L, updated.amountHistory[0].amount)
        assertEquals("2026-05", updated.amountHistory[1].effectiveYearMonth)
        assertEquals(1_500L, updated.amountHistory[1].amount)
        assertEquals(1, updated.pauseIntervals.size)

        val added = commit.charityUpserts.first { it.isNew }.donation
        assertEquals(CharityDonationKind.ONE_TIME, added.kind)
        assertEquals(CharityDonationFrequency.ONE_TIME, added.frequency)
        assertEquals(2_000L, added.amount)
    }

    @Test
    fun mortgageReconciliation_matchesExistingLoanWritesOverrideAndSkipsDuplicatePeriod() {
        val existingLoan = MortgageLoan(
            id = "mtg-1",
            loanName = "林口小窩房貸",
            bankName = "玉山銀行",
            principalAmount = 10_000_000L,
            totalMonths = 360,
            gracePeriodMonths = 0,
            repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
            initialAnnualRate = 2.185,
            startDate = "2024-05-01",
            paymentDay = 15,
            paymentOverrides = listOf(
                MortgagePaymentOverride(
                    period = 24,
                    actualTotalPayment = 37_890L,
                    actualPrincipal = 20_100L,
                    actualInterest = 17_790L
                )
            )
        )

        val parsed = ParsedStatementDocument(
            bankName = "玉山商業銀行",
            statementMonth = "2026-05",
            statementClosingDay = null,
            paymentDueDay = 15,
            items = listOf(
                // 第 24 期（2026-04）已記錄同金額 → 應自動 SKIP
                ParsedStatementLine(
                    merchantName = "玉山房貸本息扣款",
                    transactionDate = "2026-04-15",
                    amount = 37_890L,
                    kind = StatementLineKind.MORTGAGE,
                    mortgagePrincipal = 20_100L,
                    mortgageInterest = 17_790L
                ),
                // 第 25 期（2026-05）尚未記錄 → 應自動 UPDATE_EXISTING
                ParsedStatementLine(
                    merchantName = "玉山房貸本息扣款",
                    transactionDate = "2026-05-15",
                    amount = 38_100L,
                    kind = StatementLineKind.MORTGAGE,
                    mortgagePrincipal = 20_350L,
                    mortgageInterest = 17_750L,
                    mortgageEndingPrincipal = 9_499_550L
                )
            )
        )

        val details = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = emptyList(),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            existingCharities = emptyList(),
            existingMortgages = listOf(existingLoan),
            today = LocalDate.of(2026, 5, 16)
        )

        val match24 = details.items[0].matchInfo as StatementMatchInfo.ExistingMortgage
        assertEquals(24, match24.matchedPeriod)
        assertTrue(match24.alreadyRecordedSamePayment)
        assertEquals(StatementItemDecision.SKIP, details.items[0].decision)

        val match25 = details.items[1].matchInfo as StatementMatchInfo.ExistingMortgage
        assertEquals(25, match25.matchedPeriod)
        assertFalse(match25.alreadyRecordedSamePayment)
        assertEquals(StatementItemDecision.UPDATE_EXISTING, details.items[1].decision)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = details.bankResolution,
            items = details.items,
            existingBanks = emptyList(),
            existingMortgages = listOf(existingLoan),
            today = LocalDate.of(2026, 5, 16)
        )

        // 純房貸通知單不應誤建信用卡記帳帳戶
        assertNull(commit.newBookkeepingAccount)
        assertEquals(1, commit.mortgageUpserts.size)
        val upsert = commit.mortgageUpserts.single()
        assertFalse(upsert.isNew)
        assertEquals("mtg-1", upsert.loan.id)
        assertEquals(38_100L, upsert.loan.bankActualMonthlyPayment)
        assertEquals(2, upsert.loan.paymentOverrides.size)
        val override25 = upsert.loan.paymentOverrides.first { it.period == 25 }
        assertEquals(38_100L, override25.actualTotalPayment)
        assertEquals(20_350L, override25.actualPrincipal)
        assertEquals(17_750L, override25.actualInterest)
        assertEquals(9_499_550L, override25.overrideEndingPrincipal)
    }

    @Test
    fun mortgageReconciliation_newLoanValidatesPrincipalAndCreatesLoanWithFirstOverride() {
        val parsed = ParsedStatementDocument(
            bankName = "臺灣銀行",
            statementMonth = "2026-05",
            statementClosingDay = null,
            paymentDueDay = 15,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "青安房屋貸款扣款",
                    transactionDate = "2026-05-15",
                    amount = 32_000L,
                    kind = StatementLineKind.MORTGAGE,
                    mortgagePrincipal = 18_000L,
                    mortgageInterest = 14_000L,
                    mortgageAnnualRate = 2.06
                )
            )
        )

        val details = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = emptyList(),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            existingCharities = emptyList(),
            existingMortgages = emptyList(),
            today = LocalDate.of(2026, 5, 16)
        )

        val draft = details.items.single()
        assertEquals(StatementTargetDestination.MORTGAGE, draft.targetDestination)
        assertTrue(draft.isNewMortgageMode)
        // 未填原始貸款總本金時，必須阻擋匯入
        assertFalse(draft.isDraftValidForCommit)

        val completed = draft.copy(
            mortgageNewLoanPrincipal = 9_000_000L,
            mortgageNewTotalMonths = 360,
            mortgageNewAnnualRate = 2.06
        )
        assertTrue(completed.isDraftValidForCommit)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = details.bankResolution,
            items = listOf(completed),
            existingBanks = emptyList(),
            existingMortgages = emptyList(),
            today = LocalDate.of(2026, 5, 16)
        )
        assertNull(commit.newBookkeepingAccount)
        assertEquals(1, commit.mortgageUpserts.size)
        val created = commit.mortgageUpserts.single()
        assertTrue(created.isNew)
        assertEquals(9_000_000L, created.loan.principalAmount)
        assertEquals(360, created.loan.totalMonths)
        assertEquals(2.06, created.loan.initialAnnualRate, 0.0001)
        assertEquals(1, created.loan.paymentOverrides.size)
        assertEquals(32_000L, created.loan.paymentOverrides.single().actualTotalPayment)
    }

    @Test
    fun statementImportViewModel_switchesAcrossAllFourDestinationsWithAutoMatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existingCharity = CharityDonation(
                id = "ch-1",
                organizationName = "家扶基金會",
                amount = 1_000L,
                kind = CharityDonationKind.RECURRING,
                frequency = CharityDonationFrequency.MONTHLY,
                startDate = "2025-01-10"
            )
            val existingLoan = MortgageLoan(
                id = "mtg-1",
                loanName = "玉山自住房貸",
                bankName = "玉山銀行",
                principalAmount = 10_000_000L,
                totalMonths = 360,
                initialAnnualRate = 2.185,
                startDate = "2025-05-01",
                paymentDay = 15
            )
            val fakeReader = FakeStatementPdfReader(requiredPassword = null, pageCount = 1)
            val fakeParser = FakeStatementAiParser(
                result = ParsedStatementDocument(
                    bankName = "玉山銀行",
                    statementMonth = "2026-05",
                    statementClosingDay = 10,
                    paymentDueDay = 25,
                    items = listOf(
                        ParsedStatementLine(
                            merchantName = "一般待分類項目",
                            transactionDate = "2026-05-15",
                            amount = 38_000L,
                            kind = StatementLineKind.SINGLE
                        )
                    )
                )
            )
            val app: Application = RuntimeEnvironment.getApplication()
            val vm = StatementImportViewModel(app, fakeReader, fakeParser)

            vm.openPdfUri(Uri.parse("content://test/four_way.pdf"))
            advanceUntilIdle()
            vm.analyzeSelectedPages(
                existingBanks = emptyList(),
                existingInstallments = emptyList(),
                existingDailyExpenses = emptyList(),
                existingCharities = listOf(existingCharity),
                existingMortgages = listOf(existingLoan),
                customDailyCategories = emptyList(),
                customInstallmentCategories = emptyList(),
                isEnglish = false
            )
            advanceUntilIdle()

            val initial = vm.sessionState.value as StatementImportSessionState.ReviewReady
            val itemId = initial.items.single().id
            assertEquals(StatementTargetDestination.DAILY_EXPENSE, initial.items.single().targetDestination)

            // 切換至愛心公益
            vm.switchItemDestination(itemId, StatementTargetDestination.CHARITY)
            val afterCharity = (vm.sessionState.value as StatementImportSessionState.ReviewReady).items.single()
            assertEquals(StatementTargetDestination.CHARITY, afterCharity.targetDestination)

            // 切換至築巢房貸 → 自動關聯既有玉山房貸並切為 UPDATE_EXISTING
            vm.switchItemDestination(itemId, StatementTargetDestination.MORTGAGE)
            val afterMortgage = (vm.sessionState.value as StatementImportSessionState.ReviewReady).items.single()
            assertEquals(StatementTargetDestination.MORTGAGE, afterMortgage.targetDestination)
            assertEquals("mtg-1", afterMortgage.mortgageTargetLoanId)
            assertTrue(afterMortgage.matchInfo is StatementMatchInfo.ExistingMortgage)
            assertEquals(StatementItemDecision.UPDATE_EXISTING, afterMortgage.decision)

            // 再切回日常小帳 → 重置為 NewItem / ADD_NEW
            vm.switchItemDestination(itemId, StatementTargetDestination.DAILY_EXPENSE)
            val backToDaily = (vm.sessionState.value as StatementImportSessionState.ReviewReady).items.single()
            assertEquals(StatementTargetDestination.DAILY_EXPENSE, backToDaily.targetDestination)
            assertEquals(StatementItemDecision.ADD_NEW, backToDaily.decision)
        } finally {
            Dispatchers.resetMain()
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

    @Test
    fun unifiedBillingCycle_crossClosingDateItemsStayInSameCycleAndSumTogether() {
        val bank = BankSetting(
            id = "b-esun",
            bankName = "玉山銀行",
            statementClosingDay = 21,
            paymentDueDay = 6
        )
        val existingManual = DailyExpense(
            id = "dexp-manual-nov20",
            title = "便利商店",
            amount = 150L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            expenseDate = "2026-11-20",
            billingCycle = null
        )
        val parsed = ParsedStatementDocument(
            bankName = "玉山銀行",
            statementMonth = "2026-12",
            statementClosingDay = 21,
            paymentDueDay = 6,
            items = listOf(
                ParsedStatementLine("便利商店", "2026-11-20", 150L, StatementLineKind.SINGLE),
                ParsedStatementLine("晚餐", "2026-12-05", 450L, StatementLineKind.SINGLE),
                ParsedStatementLine("網購假日延後結帳", "2026-12-22", 1200L, StatementLineKind.SINGLE)
            )
        )
        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = listOf(existingManual),
            today = LocalDate.of(2026, 12, 23)
        )
        assertEquals("2026-12", reconciled.billingCycle)
        // 將被標記重複的既有項目改為 UPDATE_EXISTING，確保新建與更新皆寫入同一期
        val itemsToCommit = reconciled.items.map { item ->
            if (item.decision == StatementItemDecision.SKIP) {
                item.copy(decision = StatementItemDecision.UPDATE_EXISTING)
            } else {
                item
            }
        }
        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = reconciled.bankResolution,
            items = itemsToCommit,
            existingBanks = listOf(bank),
            today = LocalDate.of(2026, 12, 23),
            statementMonth = parsed.statementMonth,
            settlementStatus = reconciled.settlementStatus
        )
        val committedExpenses = commit.dailyExpenseUpserts.map { it.expense }
        assertEquals(3, committedExpenses.size)
        assertTrue(committedExpenses.all { it.billingCycle == "2026-12" })

        val summary = io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator.calculateSummary(
            items = emptyList(),
            bankSettings = listOf(bank),
            includeDailyExpenses = true,
            allDailyExpenses = committedExpenses,
            referenceDate = LocalDate.of(2026, 12, 28)
        )
        val esunRow = summary.bankSummaryRows.first { it.bankName == "玉山銀行" }
        assertEquals(1800L, esunRow.monthlyDue)
        assertEquals(3, esunRow.activeCount)
    }

    @Test
    fun unifiedBillingCycle_sameMonthDueBankPendingUsesStatementMonthNotAlignedPrevCycle() {
        val bank = BankSetting(
            id = "b-same",
            bankName = "國泰世華",
            statementClosingDay = 5,
            paymentDueDay = 20
        )
        val parsed = ParsedStatementDocument(
            bankName = "國泰世華",
            statementMonth = "2026-12",
            statementClosingDay = 5,
            paymentDueDay = 20,
            items = listOf(
                ParsedStatementLine("咖啡", "2026-11-28", 120L, StatementLineKind.SINGLE),
                ParsedStatementLine("手機分期 03/12", "2026-12-01", 2000L, StatementLineKind.INSTALLMENT, 3, 12)
            )
        )
        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 10)
        )
        assertEquals("2026-12", reconciled.billingCycle)
        assertEquals(StatementSettlementStatus.PENDING_PAYMENT, reconciled.settlementStatus)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = reconciled.bankResolution,
            items = reconciled.items,
            existingBanks = listOf(bank),
            today = LocalDate.of(2026, 12, 10),
            statementMonth = parsed.statementMonth,
            settlementStatus = reconciled.settlementStatus
        )
        assertEquals("2026-12", commit.dailyExpenseUpserts.single().expense.billingCycle)
        // 分期自動結算基準仍維持 2026-11，不受日常刷卡歸屬期別修正影響
        assertEquals("2026-11", commit.installmentUpserts.single().item.lastAutoSettledCycle)
    }

    @Test
    fun unifiedBillingCycle_crossMonthDueHeaderPaymentMonthCorrectedToClosingMonth() {
        val resolved = StatementReconciliationEngine.resolveStatementBillingCycle(
            statementMonth = "2027-01",
            closingDay = 21,
            paymentDueDay = 6,
            transactionDates = listOf("2026-11-25", "2026-12-10", "2026-12-18"),
            today = LocalDate.of(2026, 12, 26)
        )
        assertEquals("2026-12", resolved)
    }

    @Test
    fun unifiedBillingCycle_singleLatePostingDoesNotDowngradeStatementMonth() {
        val resolved = StatementReconciliationEngine.resolveStatementBillingCycle(
            statementMonth = "2026-12",
            closingDay = 21,
            paymentDueDay = 6,
            transactionDates = listOf("2026-11-20"),
            today = LocalDate.of(2026, 12, 26)
        )
        assertEquals("2026-12", resolved)
    }

    @Test
    fun unifiedBillingCycle_nullStatementMonthUsesMajorityAndOverrideTakesPrecedence() {
        val majority = StatementReconciliationEngine.resolveStatementBillingCycle(
            statementMonth = null,
            closingDay = 21,
            paymentDueDay = 6,
            transactionDates = listOf("2026-11-18", "2026-12-02", "2026-12-15"),
            today = LocalDate.of(2026, 12, 26)
        )
        assertEquals("2026-12", majority)

        val bank = BankSetting("b-ovr", "星展銀行", 21, 6)
        val parsed = ParsedStatementDocument(
            bankName = "星展銀行",
            statementMonth = "2026-12",
            statementClosingDay = 21,
            paymentDueDay = 6,
            items = listOf(
                ParsedStatementLine("餐費", "2026-12-01", 300L, StatementLineKind.SINGLE),
                ParsedStatementLine("交通", "2026-12-15", 500L, StatementLineKind.SINGLE)
            )
        )
        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 26)
        )
        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = reconciled.bankResolution,
            items = reconciled.items,
            existingBanks = listOf(bank),
            today = LocalDate.of(2026, 12, 26),
            statementMonth = parsed.statementMonth,
            settlementStatus = reconciled.settlementStatus,
            billingCycleOverride = "2027-01"
        )
        assertTrue(commit.dailyExpenseUpserts.all { it.expense.billingCycle == "2027-01" })
    }

    @Test
    fun taishinStatementRebates_excludesAutoDebitPairsSingleRebatesAndKeepsStandaloneCashRebate() {
        val bank = BankSetting("b-taishin", "台新銀行", statementClosingDay = 12, paymentDueDay = 27)
        val parsed = ParsedStatementDocument(
            bankName = "台新銀行",
            statementMonth = "2026-12",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                // 上期帳單自動扣繳 -> 必須完全排除
                ParsedStatementLine("台新銀行帳戶自動轉帳扣繳台新信用卡款", "2026-12-02", -545L, StatementLineKind.SINGLE),
                // 115/11/17 兩筆 30 元 + 同日兩筆單筆折抵 -9、-2 -> 依序 1 對 1 合併為 21 與 28
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-17", 30L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name),
                ParsedStatementLine("信用卡消費折抵_ＴＳ＊臺北大眾捷運", "2026-11-17", -9L, StatementLineKind.SINGLE),
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-17", 30L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name),
                ParsedStatementLine("信用卡消費折抵_ＴＳ＊臺北大眾捷運", "2026-11-17", -2L, StatementLineKind.SINGLE),
                // 115/11/20 兩筆 30 元 + 一筆 -8 -> 一筆維持 30，最接近的一筆合併為 22
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-20", 30L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name),
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-20", 30L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name),
                ParsedStatementLine("信用卡消費折抵_ＴＳ＊臺北大眾捷運", "2026-11-20", -8L, StatementLineKind.SINGLE),
                // 全額折抵（30 + -30 = 0）-> 自動略過不佔帳本
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-21", 30L, StatementLineKind.SINGLE),
                ParsedStatementLine("信用卡消費折抵_ＴＳ＊臺北大眾捷運", "2026-11-21", -30L, StatementLineKind.SINGLE),
                // 115/12/05 獨立現金折抵 -96 -> 無同日正數消費，保留為負數日常支出
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-12-05", -96L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name)
            )
        )

        val details = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 15),
            isEnglish = false
        )

        // 確認自動轉帳扣繳 -545 與全額抵銷 11/21 皆不在清單中
        assertFalse(details.items.any { it.title.contains("自動轉帳扣繳") })
        assertFalse(details.items.any { it.transactionDate == "2026-11-21" })

        val nov17 = details.items.filter { it.transactionDate == "2026-11-17" }
        assertEquals(listOf(21L, 28L), nov17.map { it.amount })
        assertEquals("原額 NT$30 · 折抵 -NT$9", nov17[0].notes)
        assertEquals("原額 NT$30 · 折抵 -NT$2", nov17[1].notes)

        val nov20 = details.items.filter { it.transactionDate == "2026-11-20" }
        assertEquals(listOf(30L, 22L), nov20.map { it.amount })
        assertEquals("", nov20[0].notes)
        assertEquals("原額 NT$30 · 折抵 -NT$8", nov20[1].notes)

        val dec05 = details.items.single { it.transactionDate == "2026-12-05" }
        assertEquals(-96L, dec05.amount)
        assertTrue(dec05.isRebateOrRefund)
        assertTrue(dec05.isDraftValidForCommit)
        assertEquals(StatementTargetDestination.DAILY_EXPENSE, dec05.targetDestination)

        val commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = details.bankResolution,
            items = details.items,
            existingBanks = listOf(bank),
            today = LocalDate.of(2026, 12, 15),
            statementMonth = parsed.statementMonth,
            settlementStatus = details.settlementStatus
        )
        assertEquals(5, commit.dailyExpenseUpserts.size)
        val dec05Committed = commit.dailyExpenseUpserts.map { it.expense }.single { it.expenseDate == "2026-12-05" }
        assertEquals(-96L, dec05Committed.amount)
        assertTrue(dec05Committed.isRebateOrRefund)
        assertEquals(21L + 28L + 30L + 22L - 96L, commit.dailyExpenseUpserts.sumOf { it.expense.amount })
    }

    @Test
    fun nativePdfRawTextFallback_recoversOmittedRebatesWithoutDuplicatingOrIncludingAutoDebit() {
        val rawPdfText = """
            115/12/02 115/12/02 台新銀行帳戶自動轉帳扣繳台新信用卡款 -545
            Richart卡(原@GoGo悠遊御璽) (卡號末四碼:8105)
            115/11/17 115/11/18 ＴＳ＊臺北大眾捷運TAIPEI 30 TW
            115/11/17 115/12/04 信用卡消費折抵_ＴＳ＊臺北大眾捷
            運 -9
            115/11/17 115/11/18 ＴＳ＊臺北大眾捷運TAIPEI 30 TW
            115/11/17 115/11/19 信用卡消費折抵_ＴＳ＊臺北大眾捷
            運 -2
            115/12/05 115/12/08 ＴＳ＊臺北大眾捷運TAIPEI -96 TW
        """.trimIndent()

        val bank = BankSetting("b-taishin", "台新銀行", statementClosingDay = 12, paymentDueDay = 27)
        // 模擬舊版雲端 Prompt 只回傳正數消費、遺漏所有負數折抵行
        val aiOmittedNegatives = ParsedStatementDocument(
            bankName = "台新銀行",
            statementMonth = "2026-12",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-17", 30L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name),
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-11-17", 30L, StatementLineKind.SINGLE, suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name)
            ),
            rawExtractedTextHint = rawPdfText
        )

        val recovered = StatementReconciliationEngine.reconcileWithDetails(
            parsed = aiOmittedNegatives,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 15)
        )
        assertEquals(3, recovered.items.size)
        assertEquals(listOf(-96L, 21L, 28L), recovered.items.map { it.amount }.sorted())
        assertFalse(recovered.items.any { it.amount == -545L })

        // 若 AI 已完整回傳負數行，原文字補撈不得重複新增
        val aiIncludedNegatives = aiOmittedNegatives.copy(
            items = aiOmittedNegatives.items + listOf(
                ParsedStatementLine("信用卡消費折抵_ＴＳ＊臺北大眾捷運", "2026-11-17", -9L, StatementLineKind.SINGLE),
                ParsedStatementLine("信用卡消費折抵_ＴＳ＊臺北大眾捷運", "2026-11-17", -2L, StatementLineKind.SINGLE),
                ParsedStatementLine("ＴＳ＊臺北大眾捷運TAIPEI", "2026-12-05", -96L, StatementLineKind.SINGLE)
            )
        )
        val noDuplicate = StatementReconciliationEngine.reconcileWithDetails(
            parsed = aiIncludedNegatives,
            existingBanks = listOf(bank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 12, 15)
        )
        assertEquals(listOf(-96L, 21L, 28L), noDuplicate.items.map { it.amount }.sorted())
    }

    @Test
    fun nativePdfRawTextFallback_prefersRightmostTwdNegativeAmountOverForeignCurrencyColumn() {
        val rawPdfText = "115/12/05 115/12/08 SAMPLE SHOP -3.00 USD -96 TW"
        val extracted = StatementReconciliationEngine.extractNegativeCreditsFromRawTextHint(
            rawTextHint = rawPdfText,
            statementMonth = "2026-12",
            fallbackIso = "2026-12-15"
        )
        assertEquals(1, extracted.size)
        assertEquals(-96L, extracted.single().amount)
        assertEquals("2026-12-05", extracted.single().transactionDate)
    }

    @Test
    fun parsedStatementDocumentFromJson_acceptsSignedNegativeRebatesAndForcesSingleKind() {
        val json = """
            {
              "bankName": "台新銀行",
              "statementMonth": "2026-12",
              "statementClosingDay": 12,
              "paymentDueDay": 27,
              "items": [
                {"merchantName": "ＴＳ＊臺北大眾捷運TAIPEI", "transactionDate": "2026-11-17", "amount": 30, "kind": "SINGLE"},
                {"merchantName": "信用卡消費折抵_ＴＳ＊臺北大眾捷運", "transactionDate": "2026-11-17", "amount": -9, "kind": "INSTALLMENT"},
                {"merchantName": "ＴＳ＊臺北大眾捷運TAIPEI", "transactionDate": "2026-12-05", "amount": "－NT$96", "kind": "SINGLE"},
                {"merchantName": "無效零元", "transactionDate": "2026-12-05", "amount": 0, "kind": "SINGLE"}
              ]
            }
        """.trimIndent()

        val parsed = requireNotNull(ParsedStatementDocument.fromJsonString(json))
        assertEquals(3, parsed.items.size)
        assertEquals(listOf(30L, -9L, -96L), parsed.items.map { it.amount })
        assertTrue(parsed.items.filter { it.amount < 0L }.all { it.kind == StatementLineKind.SINGLE })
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
