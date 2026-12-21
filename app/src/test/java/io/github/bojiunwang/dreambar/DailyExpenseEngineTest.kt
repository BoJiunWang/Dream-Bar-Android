package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.widget.DreamWidgetDataProvider
import io.github.bojiunwang.dreambar.widget.DreamWidgetDisplayConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * 檔案層級：Test / 一般日常記帳核心引擎、總覽歸戶、匯出備份與小工具快照單元測試
 * 套用模式：Robolectric JVM Unit Tests（支援 org.json 序列化驗證，零模擬器依賴）
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證日常支出統計、預算進度警示（<80%／80%–99%／>=100%）、剩餘日均建議額度、分類佔比與近 6 個月趨勢。
 * 2. 驗證固定日常開銷範本的冪等具現化（含 2 月 28/29 大小月收斂、重複執行零重複入帳、手動刪除後不強迫重生）。
 * 3. 驗證信用卡歸戶銀行帳單與現金／行動支付／轉帳隔離，並鎖定總覽「日常小帳併入開關」絕不污染剩餘欠款與清償進度。
 * 4. 驗證 JSON v6 完整備份還原（向下相容 v5）、日常支出 UTF-8 BOM CSV 匯出，以及桌面小工具日常快照與設定序列化。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyExpenseEngineTest {

    private fun sampleInstallment(
        id: String = "inst_1",
        bank: String = "國泰世華",
        amountPerPeriod: Long = 3_000L,
        totalPeriods: Int = 12,
        remainingPeriods: Int = 6
    ) = InstallmentItem(
        id = id,
        itemName = "筆電圓夢",
        bankName = bank,
        totalAmount = amountPerPeriod * totalPeriods,
        totalPeriods = totalPeriods,
        remainingPeriods = remainingPeriods,
        amountPerPeriod = amountPerPeriod,
        firstPeriodAmount = amountPerPeriod,
        interestRate = 0.0,
        billingDay = 15,
        purchaseDate = "2026-01-10",
        category = "ELECTRONICS"
    )

    private fun sampleExpense(
        id: String,
        title: String,
        amount: Long,
        category: String = DailyExpenseCategory.FOOD.name,
        paymentMethod: DailyPaymentMethod = DailyPaymentMethod.CASH,
        bankName: String = "",
        expenseDate: String = "2026-05-10",
        recurringTemplateId: String? = null,
        generatedCycle: String? = null
    ) = DailyExpense(
        id = id,
        title = title,
        amount = amount,
        category = category,
        paymentMethod = paymentMethod,
        bankName = bankName,
        expenseDate = expenseDate,
        recurringTemplateId = recurringTemplateId,
        generatedCycle = generatedCycle
    )

    @Test
    fun summarize_calculatesMonthlyTotalsBudgetStatusesAndDailyAllowance() {
        val month = YearMonth.of(2026, 5)
        val today = LocalDate.of(2026, 5, 22) // 含 5/22 至 5/31 共 10 天
        val expenses = listOf(
            sampleExpense("e1", "午餐拉麵", 300L, DailyExpenseCategory.FOOD.name, DailyPaymentMethod.CASH, "", "2026-05-10"),
            sampleExpense("e2", "咖啡廳", 500L, DailyExpenseCategory.FOOD.name, DailyPaymentMethod.MOBILE_PAY, "", "2026-05-10"),
            sampleExpense("e3", "捷運月票", 1_200L, DailyExpenseCategory.TRANSPORT.name, DailyPaymentMethod.CREDIT_CARD, "玉山銀行", "2026-05-02"),
            sampleExpense("e4", "上月晚餐", 2_000L, DailyExpenseCategory.FOOD.name, DailyPaymentMethod.CASH, "", "2026-04-20")
        )

        // 1. 未設預算
        val unset = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = null,
            referenceDate = today
        )
        assertEquals(2_000L, unset.monthTotal)
        assertEquals(3, unset.monthExpenseCount)
        assertEquals(DailyBudgetStatus.UNSET, unset.budgetStatus)
        assertNull(unset.suggestedDailyAllowance)
        assertEquals(2, unset.dayGroups.size)
        assertEquals("2026-05-10", unset.dayGroups[0].dateIso)
        assertEquals(800L, unset.dayGroups[0].dayTotal)
        assertEquals(6, unset.monthlyTrend.size)
        assertEquals(2_000L, unset.monthlyTrend[4].totalAmount) // 2026-04
        assertEquals(2_000L, unset.monthlyTrend[5].totalAmount) // 2026-05
        assertTrue(unset.monthlyTrend[5].isSelectedMonth)

        // 2. 健康區間 (<80%)：預算 10,000，已花 2,000（20%），剩餘 8,000 / 10 天 = 800
        val healthy = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 10_000L,
            referenceDate = today
        )
        assertEquals(DailyBudgetStatus.HEALTHY, healthy.budgetStatus)
        assertEquals(8_000L, healthy.remainingBudget)
        assertEquals(0L, healthy.overBudgetAmount)
        assertEquals(10, healthy.remainingDaysInMonth)
        assertEquals(800L, healthy.suggestedDailyAllowance)

        // 3. 警戒區間 (80%~99%)：預算 2,500，已花 2,000（80%）
        val warning = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 2_500L,
            referenceDate = today
        )
        assertEquals(DailyBudgetStatus.WARNING, warning.budgetStatus)
        assertEquals(500L, warning.remainingBudget)
        assertEquals(50L, warning.suggestedDailyAllowance)

        // 4. 超支區間 (>=100%)：預算 1,500，已花 2,000（超支 500）
        val exceeded = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 1_500L,
            referenceDate = today
        )
        assertEquals(DailyBudgetStatus.EXCEEDED, exceeded.budgetStatus)
        assertEquals(0L, exceeded.remainingBudget)
        assertEquals(500L, exceeded.overBudgetAmount)
        assertNull(exceeded.suggestedDailyAllowance)
    }

    @Test
    fun planAutoMaterialization_isIdempotentClampsFebAndRespectsManualDeletion() {
        val activeTemplate = RecurringExpenseTemplate(
            id = "tmpl_rent",
            title = "租屋房租",
            amount = 15_000L,
            category = DailyExpenseCategory.HOUSING_BILLS.name,
            paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
            bankName = "",
            dayOfMonth = 31,
            startDate = "2026-01-01",
            active = true
        )
        val pausedTemplate = RecurringExpenseTemplate(
            id = "tmpl_gym",
            title = "健身房",
            amount = 1_200L,
            category = DailyExpenseCategory.HEALTH.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            dayOfMonth = 5,
            startDate = "2026-01-01",
            active = false
        )
        val futureTemplate = RecurringExpenseTemplate(
            id = "tmpl_future",
            title = "未來訂閱",
            amount = 390L,
            category = DailyExpenseCategory.ENTERTAINMENT.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "國泰世華",
            dayOfMonth = 1,
            startDate = "2026-06-01",
            active = true
        )

        val feb2026 = YearMonth.of(2026, 2)
        val feb28 = LocalDate.of(2026, 2, 28)

        // 第一次執行：僅 active 且未在未來的範本會具現化，且 31 日於 2026-02 收斂為 2026-02-28
        val firstPlan = DailyExpenseEngine.planAutoMaterialization(
            templates = listOf(activeTemplate, pausedTemplate, futureTemplate),
            existingExpenses = emptyList(),
            targetMonth = feb2026,
            referenceDate = feb28
        )
        assertEquals(1, firstPlan.newExpenses.size)
        val generated = firstPlan.newExpenses.first()
        assertEquals(DailyExpenseEngine.deterministicRecurringExpenseId("tmpl_rent", feb2026), generated.id)
        assertEquals("2026-02-28", generated.expenseDate)
        assertEquals("tmpl_rent", generated.recurringTemplateId)
        assertEquals("2026-02", generated.generatedCycle)
        assertEquals("2026-02", firstPlan.updatedTemplates.first().lastGeneratedCycle)

        // 第二次執行（同一份支出已存在）：應產生 0 筆，不重複入帳
        val secondPlan = DailyExpenseEngine.planAutoMaterialization(
            templates = firstPlan.updatedTemplates,
            existingExpenses = firstPlan.newExpenses,
            targetMonth = feb2026,
            referenceDate = feb28
        )
        assertTrue(secondPlan.newExpenses.isEmpty())

        // 第三次執行（模擬使用者手動刪除了本月那筆自動帶入支出，但範本已有 lastGeneratedCycle = 2026-02）：不得強迫重生
        val afterManualDeletePlan = DailyExpenseEngine.planAutoMaterialization(
            templates = firstPlan.updatedTemplates,
            existingExpenses = emptyList(),
            targetMonth = feb2026,
            referenceDate = feb28
        )
        assertTrue(afterManualDeletePlan.newExpenses.isEmpty())
    }

    @Test
    fun dashboardToggle_rollsCreditCardIntoBankBillingAndNeverMutatesDebtOrProgress() {
        val installments = listOf(sampleInstallment(bank = "國泰世華", amountPerPeriod = 3_000L, totalPeriods = 12, remainingPeriods = 6))
        val bankSettings = listOf(
            BankSetting(id = "b1", bankName = "國泰世華", statementClosingDay = 10, paymentDueDay = 25),
            BankSetting(id = "b2", bankName = "玉山銀行", statementClosingDay = 15, paymentDueDay = 28)
        )
        val month = YearMonth.of(2026, 5)
        val dailyExpenses = listOf(
            sampleExpense("d1", "現金午餐", 250L, paymentMethod = DailyPaymentMethod.CASH, expenseDate = "2026-05-05"),
            sampleExpense("d2", "行動支付飲料", 150L, paymentMethod = DailyPaymentMethod.MOBILE_PAY, expenseDate = "2026-05-06"),
            sampleExpense("d3", "轉帳水電費", 600L, paymentMethod = DailyPaymentMethod.BANK_TRANSFER, expenseDate = "2026-05-07"),
            sampleExpense("d4", "國泰刷卡採買", 1_000L, paymentMethod = DailyPaymentMethod.CREDIT_CARD, bankName = "國泰世華", expenseDate = "2026-05-08"),
            sampleExpense("d5", "玉山刷卡聚餐", 2_000L, paymentMethod = DailyPaymentMethod.CREDIT_CARD, bankName = "玉山銀行", expenseDate = "2026-05-09")
        )
        val dailySummary = DailyExpenseEngine.summarize(
            allExpenses = dailyExpenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 10_000L,
            referenceDate = LocalDate.of(2026, 5, 10)
        )

        // 確認現金／行動支付／轉帳獨立統計，僅信用卡歸戶銀行
        assertEquals(1_000L, dailySummary.nonCreditCardTotal)
        assertEquals(mapOf("國泰世華" to 1_000L, "玉山銀行" to 2_000L), dailySummary.creditCardBankTotals)

        val excluded = FinancialSummaryCalculator.calculateSummary(
            items = installments,
            bankSettings = bankSettings,
            referenceMonth = month,
            dailyExpensePortfolio = dailySummary,
            includeDailyExpenses = false
        )
        val included = FinancialSummaryCalculator.calculateSummary(
            items = installments,
            bankSettings = bankSettings,
            referenceMonth = month,
            dailyExpensePortfolio = dailySummary,
            includeDailyExpenses = true
        )

        // 開啟併入後：本月總支出增加 4,000（所有日常花費）
        assertEquals(3_000L, excluded.monthlyDueTotal)
        assertEquals(7_000L, included.monthlyDueTotal)

        // 銀行帳單彙整：僅刷卡金額歸戶銀行（國泰 3,000+1,000=4,000；玉山 2,000），現金／行動支付／轉帳不列入任何銀行
        val cathayRow = included.bankSummaryRows.first { it.bankName == "國泰世華" }
        val esunRow = included.bankSummaryRows.first { it.bankName == "玉山銀行" }
        assertEquals(4_000L, cathayRow.monthlyDue)
        assertEquals(2, cathayRow.activeCount)
        assertEquals(2_000L, esunRow.monthlyDue)
        assertEquals(1, esunRow.activeCount)
        assertEquals(0L, esunRow.remainingTotal)

        // 核心紅線：剩餘總欠款、總金額、已付金額、清償進度、預計繳清月、下月釋放、件數 100% 不受日常記帳影響
        assertEquals(excluded.remainingDebtTotal, included.remainingDebtTotal)
        assertEquals(excluded.totalOriginalAmount, included.totalOriginalAmount)
        assertEquals(excluded.totalPaidAmount, included.totalPaidAmount)
        assertEquals(excluded.overallProgress, included.overallProgress, 0.0001f)
        assertEquals(excluded.estimatedPayoffMonth, included.estimatedPayoffMonth)
        assertEquals(excluded.nextMonthFreedAmount, included.nextMonthFreedAmount)
        assertEquals(excluded.activeCount, included.activeCount)
        assertEquals(excluded.paidOffCount, included.paidOffCount)
    }

    @Test
    fun customCategories_validationRenameCascadeAndDeleteFallbackToOther() {
        val existing = listOf("毛孩花費", "咖啡續命")
        assertEquals(
            DailyExpenseCategoryValidationResult.Empty,
            DailyExpenseEngine.validateCustomCategory("   ", existing)
        )
        assertEquals(
            DailyExpenseCategoryValidationResult.DuplicateBuiltin,
            DailyExpenseEngine.validateCustomCategory("美味食光", existing)
        )
        assertEquals(
            DailyExpenseCategoryValidationResult.DuplicateBuiltin,
            DailyExpenseEngine.validateCustomCategory("美食充電", existing)
        )
        assertEquals(
            DailyExpenseCategoryValidationResult.DuplicateCustom,
            DailyExpenseEngine.validateCustomCategory("毛孩花費", existing)
        )
        assertTrue(
            DailyExpenseEngine.validateCustomCategory("旅行存糧", existing) is DailyExpenseCategoryValidationResult.Valid
        )

        val expenses = listOf(
            sampleExpense("e1", "貓砂", 450L, category = "毛孩花費"),
            sampleExpense("e2", "拿鐵", 120L, category = DailyExpenseCategory.FOOD.name)
        )
        val templates = listOf(
            RecurringExpenseTemplate(
                id = "t1",
                title = "定期貓糧",
                amount = 1_200L,
                category = "毛孩花費",
                startDate = "2026-01-01"
            )
        )

        val renamedExpenses = DailyExpenseEngine.expensesAffectedByCategoryRename(expenses, "毛孩花費", "主子基金")
        assertEquals(1, renamedExpenses.size)
        assertEquals("主子基金", renamedExpenses.first().category)

        val renamedTemplates = DailyExpenseEngine.templatesAffectedByCategoryRename(templates, "毛孩花費", "主子基金")
        assertEquals(1, renamedTemplates.size)
        assertEquals("主子基金", renamedTemplates.first().category)

        val deletedExpenses = DailyExpenseEngine.expensesAffectedByCategoryDelete(expenses, "毛孩花費")
        assertEquals(1, deletedExpenses.size)
        assertEquals(DailyExpenseCategory.OTHER.name, deletedExpenses.first().category)

        val deletedTemplates = DailyExpenseEngine.templatesAffectedByCategoryDelete(templates, "毛孩花費")
        assertEquals(1, deletedTemplates.size)
        assertEquals(DailyExpenseCategory.OTHER.name, deletedTemplates.first().category)
    }

    @Test
    fun exportImport_v6RoundTripLegacyV5CompatibilityAndDailyCsvBom() {
        val expenses = listOf(
            sampleExpense(
                id = "dexp_001",
                title = "手沖咖啡, 燕麥奶",
                amount = 180L,
                category = "毛孩花費",
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-05-12"
            ),
            sampleExpense(
                id = "dexp_002",
                title = "午餐便當",
                amount = 110L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CASH,
                bankName = "",
                expenseDate = "2026-05-11"
            )
        )
        val templates = listOf(
            RecurringExpenseTemplate(
                id = "rexp_001",
                title = "Spotify 家庭方案",
                amount = 268L,
                category = DailyExpenseCategory.ENTERTAINMENT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "國泰世華",
                dayOfMonth = 15,
                startDate = "2026-01-01",
                active = true,
                lastGeneratedCycle = "2026-05"
            )
        )

        val json = ExportImportCodec.toJsonBackup(
            items = listOf(sampleInstallment()),
            bankSettings = emptyList(),
            dailyExpenses = expenses,
            recurringExpenses = templates,
            customExpenseCategories = listOf("毛孩花費"),
            monthlyDailyBudget = 18_000L
        )
        val restored = ExportImportCodec.parseJsonBackup(json).getOrThrow()
        assertEquals(2, restored.dailyExpenses.size)
        assertEquals("玉山銀行", restored.dailyExpenses.first { it.id == "dexp_001" }.bankName)
        assertEquals(1, restored.recurringExpenses.size)
        assertEquals("2026-05", restored.recurringExpenses.first().lastGeneratedCycle)
        assertEquals(listOf("毛孩花費"), restored.customExpenseCategories)
        assertEquals(18_000L, restored.monthlyDailyBudget)

        // 向下相容舊版 v5（無 dailyExpenses / recurringExpenses / monthlyDailyBudget 欄位）
        val legacyV5Json = """{"version":5,"installments":[],"bankSettings":[]}"""
        val legacyParsed = ExportImportCodec.parseJsonBackup(legacyV5Json).getOrThrow()
        assertTrue(legacyParsed.dailyExpenses.isEmpty())
        assertTrue(legacyParsed.recurringExpenses.isEmpty())
        assertNull(legacyParsed.monthlyDailyBudget)

        // 日常支出 CSV（含 UTF-8 BOM 與逗號跳脫）
        val csv = ExportImportCodec.toDailyExpensesCsvUtf8(expenses, isEnglish = false)
        assertTrue(csv.startsWith("\uFEFF消費日期,品項名稱,生活分類,金額,付款方式,信用卡銀行,來源,備註"))
        assertTrue(csv.contains("\"手沖咖啡, 燕麥奶\""))
        assertTrue(csv.contains("玉山銀行"))
    }

    @Test
    fun widgetSnapshotAndConfig_includeDailyExpensesMetricsAndPreserveDefaults() {
        val defaultCfg = DreamWidgetDisplayConfig.DEFAULT
        assertFalse(defaultCfg.showDailyExpenses)

        val enabledCfg = defaultCfg.copy(showDailyExpenses = true)
        val restoredCfg = DreamWidgetDisplayConfig.fromJsonString(enabledCfg.toJsonString())
        assertTrue(restoredCfg.showDailyExpenses)

        val snapshot = DreamWidgetDataProvider.buildSnapshot(
            installments = listOf(sampleInstallment()),
            bankSettings = emptyList(),
            dailyExpenses = listOf(
                sampleExpense("d1", "早午餐", 350L, expenseDate = "2026-05-10"),
                sampleExpense("d2", "電影票", 650L, expenseDate = "2026-05-11")
            ),
            includeDailyExpenses = false,
            monthlyDailyBudget = 5_000L,
            referenceDate = LocalDate.of(2026, 5, 15)
        )
        assertEquals(1_000L, snapshot.dailyMonthTotal)
        assertEquals(5_000L, snapshot.dailyMonthlyBudget)
        assertEquals(0.2f, snapshot.dailyBudgetUsageRatio, 0.001f)
        assertEquals(2, snapshot.dailyExpenseCount)
        assertNotNull(snapshot.updatedTimeText)
    }
}
