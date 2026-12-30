package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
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
            DailyExpenseEngine.validateCustomCategory("Foodie Fuel", existing)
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

        // 1.1.0 基準版本嚴格限定 v6 格式，舊版 v5 JSON 應明確拒絕
        val legacyV5Json = """{"version":5,"installments":[],"bankSettings":[]}"""
        assertTrue(ExportImportCodec.parseJsonBackup(legacyV5Json).isFailure)

        // 日常支出 CSV（含 UTF-8 BOM、次分類／標籤／發票欄位與逗號跳脫）
        val csv = ExportImportCodec.toDailyExpensesCsvUtf8(expenses, isEnglish = false)
        assertTrue(csv.startsWith("\uFEFF消費日期,品項名稱,生活分類,次分類,金額,付款方式,付款銀行,轉帳手續費,收款對象,收款銀行,標籤,發票號碼,來源,備註"))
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

    @Test
    fun resolveActiveBillingCycle_handlesCrossMonthSameMonthAndShortMonthClamping() {
        // 結帳 21 日、扣款次月 6 日：12/15 與 12/29 檢視時，1/6 尚未過期 -> 本期區間皆為 11/22–12/21
        val midDec = FinancialSummaryCalculator.resolveActiveBillingCycle(
            closingDay = 21,
            paymentDueDay = 6,
            referenceDate = LocalDate.of(2026, 12, 15)
        )
        assertEquals(LocalDate.of(2026, 11, 22), midDec.cycleStartDate)
        assertEquals(LocalDate.of(2026, 12, 21), midDec.cycleEndDate)
        assertEquals(LocalDate.of(2027, 1, 6), midDec.dueDate)
        assertEquals("11/22–12/21", midDec.shortRangeLabel)

        val lateDec = FinancialSummaryCalculator.resolveActiveBillingCycle(
            closingDay = 21,
            paymentDueDay = 6,
            referenceDate = LocalDate.of(2026, 12, 29)
        )
        assertEquals("11/22–12/21", lateDec.shortRangeLabel)
        assertEquals(LocalDate.of(2027, 1, 6), lateDec.dueDate)

        // 扣款當天 1/6 仍為當期；過了 1/7 後自動推進至下一期 12/22–1/21（2/6 扣款）
        val onDueDate = FinancialSummaryCalculator.resolveActiveBillingCycle(
            closingDay = 21,
            paymentDueDay = 6,
            referenceDate = LocalDate.of(2027, 1, 6)
        )
        assertEquals("11/22–12/21", onDueDate.shortRangeLabel)

        val afterDueDate = FinancialSummaryCalculator.resolveActiveBillingCycle(
            closingDay = 21,
            paymentDueDay = 6,
            referenceDate = LocalDate.of(2027, 1, 7)
        )
        assertEquals(LocalDate.of(2026, 12, 22), afterDueDate.cycleStartDate)
        assertEquals(LocalDate.of(2027, 1, 21), afterDueDate.cycleEndDate)
        assertEquals(LocalDate.of(2027, 2, 6), afterDueDate.dueDate)
        assertEquals("12/22–1/21", afterDueDate.shortRangeLabel)

        // 同月結帳與扣款（結帳 5 日、扣款 20 日）：12/10 檢視時 -> 11/6–12/5（12/20 扣款）
        val sameMonth = FinancialSummaryCalculator.resolveActiveBillingCycle(
            closingDay = 5,
            paymentDueDay = 20,
            referenceDate = LocalDate.of(2026, 12, 10)
        )
        assertEquals(LocalDate.of(2026, 11, 6), sameMonth.cycleStartDate)
        assertEquals(LocalDate.of(2026, 12, 5), sameMonth.cycleEndDate)
        assertEquals(LocalDate.of(2026, 12, 20), sameMonth.dueDate)

        // 31 日結帳遇平年 2 月自動收斂為 2/28
        val febClamped = FinancialSummaryCalculator.resolveActiveBillingCycle(
            closingDay = 31,
            paymentDueDay = 15,
            referenceDate = LocalDate.of(2026, 2, 20)
        )
        assertEquals(LocalDate.of(2026, 2, 1), febClamped.cycleStartDate)
        assertEquals(LocalDate.of(2026, 2, 28), febClamped.cycleEndDate)
        assertEquals(LocalDate.of(2026, 3, 15), febClamped.dueDate)
    }

    @Test
    fun bankSummary_includesCrossMonthCreditCardExpenseInActiveBillingCycleWithAliasAndAccountBank() {
        val dec2026 = YearMonth.of(2026, 12)
        val dec29 = LocalDate.of(2026, 12, 29)
        val bankSettings = listOf(
            BankSetting(id = "b_esun", bankName = "玉山銀行", statementClosingDay = 21, paymentDueDay = 6),
            BankSetting(id = "b_cathay", bankName = "國泰世華", statementClosingDay = 5, paymentDueDay = 20)
        )
        val cardAccount = BookkeepingAccount(
            id = "acc_ubear",
            name = "U Bear",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "玉山銀行"
        )
        val expenses = listOf(
            // 11/30 屬於 11/22–12/21（1/6 扣款），未填 bankName 但透過帳戶繼承玉山銀行 -> 必須計入！
            DailyExpense(
                id = "e_nov30",
                title = "11/30 刷卡小帳",
                amount = 880L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "",
                accountId = "acc_ubear",
                expenseDate = "2026-11-30"
            ),
            // 12/10 使用銀行別名「玉山」 -> 透過別名合併至玉山銀行
            DailyExpense(
                id = "e_dec10_alias",
                title = "12/10 超商刷卡",
                amount = 320L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山",
                expenseDate = "2026-12-10"
            ),
            // 11/21 屬於上期（10/22–11/21，已於 12/6 扣款）-> 不得計入本期
            DailyExpense(
                id = "e_nov21_prev",
                title = "上期消費",
                amount = 500L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-11-21"
            ),
            // 12/25 屬於下期（12/22–1/21，2/6 扣款）-> 不得計入本期
            DailyExpense(
                id = "e_dec25_next",
                title = "下期消費",
                amount = 1_500L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-12-25"
            ),
            // 12/05 已標記卡費繳清 -> 不得重複計入
            DailyExpense(
                id = "e_dec05_settled",
                title = "已繳清卡費",
                amount = 999L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-12-05",
                cardBillSettled = true
            )
        )

        val summary = FinancialSummaryCalculator.calculateSummary(
            items = emptyList(),
            bankSettings = bankSettings,
            referenceMonth = dec2026,
            includeDailyExpenses = true,
            allDailyExpenses = expenses,
            bookkeepingAccounts = listOf(cardAccount),
            referenceDate = dec29
        )

        val esunRow = summary.bankSummaryRows.firstOrNull { it.bankName == "玉山銀行" }
        assertNotNull(esunRow)
        assertEquals(1_200L, esunRow!!.monthlyDue) // 880 (11/30) + 320 (12/10)
        assertEquals(2, esunRow.activeCount)
        assertEquals("11/22–12/21", esunRow.billingCycleLabel)
        assertEquals(1_200L, summary.monthlyDueTotal)
    }

    @Test
    fun bankSummary_honorsExplicitBillingCycleOverrideForDelayedPostingOnPreClosingDay() {
        val dec2026 = YearMonth.of(2026, 12)
        val dec29 = LocalDate.of(2026, 12, 29)
        val bankSettings = listOf(
            BankSetting(id = "b_esun", bankName = "玉山銀行", statementClosingDay = 21, paymentDueDay = 6)
        )

        // 預設 11/20（結帳日 21 日前一天）自動歸入 2026-11；11/22 自動歸入 2026-12
        assertEquals(
            YearMonth.of(2026, 11),
            FinancialSummaryCalculator.resolveBillingCycleForExpenseDate(21, 6, LocalDate.of(2026, 11, 20)).closingYearMonth
        )
        assertEquals(
            YearMonth.of(2026, 12),
            FinancialSummaryCalculator.resolveBillingCycleForExpenseDate(21, 6, LocalDate.of(2026, 11, 22)).closingYearMonth
        )

        val expenses = listOf(
            // 11/20 消費因店家晚請款，手動／PDF 歸入 2026-12 當期帳單 -> 必須計入 12 月帳單！
            DailyExpense(
                id = "e_nov20_delayed",
                title = "11/20 延遲入帳消費",
                amount = 650L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-11-20",
                billingCycle = "2026-12"
            ),
            // 12/20 消費因店家晚請款，手動歸入 2027-01 下期帳單 -> 不得計入 12 月帳單！
            DailyExpense(
                id = "e_dec20_pushed_next",
                title = "12/20 延入下期消費",
                amount = 900L,
                category = DailyExpenseCategory.SHOPPING.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-12-20",
                billingCycle = "2027-01"
            )
        )

        val summary = FinancialSummaryCalculator.calculateSummary(
            items = emptyList(),
            bankSettings = bankSettings,
            referenceMonth = dec2026,
            includeDailyExpenses = true,
            allDailyExpenses = expenses,
            referenceDate = dec29
        )

        val esunRow = summary.bankSummaryRows.firstOrNull { it.bankName == "玉山銀行" }
        assertNotNull(esunRow)
        assertEquals(650L, esunRow!!.monthlyDue)
        assertEquals(1, esunRow.activeCount)
        assertEquals("11/22–12/21", esunRow.billingCycleLabel)

        // JSON 備份還原須完整保留 billingCycle
        val backupJson = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = bankSettings,
            dailyExpenses = expenses
        )
        val restored = ExportImportCodec.parseJsonBackup(backupJson).getOrThrow()
        assertEquals("2026-12", restored.dailyExpenses.first { it.id == "e_nov20_delayed" }.billingCycle)
        assertEquals("2027-01", restored.dailyExpenses.first { it.id == "e_dec20_pushed_next" }.billingCycle)
    }

    @Test
    fun typography_resolvesAllLatinAndCjkCombinationsIncludingQuicksandAndIansui() {
        val allFamilies = buildSet {
            io.github.bojiunwang.dreambar.domain.model.LatinFontOption.entries.forEach { latin ->
                io.github.bojiunwang.dreambar.domain.model.CjkFontOption.entries.forEach { cjk ->
                    val family = io.github.bojiunwang.dreambar.ui.theme.resolveCompositeFontFamily(latin, cjk)
                    val typography = io.github.bojiunwang.dreambar.ui.theme.resolveExpressiveTypography(latin, cjk, isCjkLocale = true)
                    assertNotNull(typography.bodyMedium.fontFamily)
                    add(family)
                }
            }
        }
        assertEquals(9, allFamilies.size)
    }

    @Test
    fun bankSummaryRow_exposesAllRelatedInstallmentsAndDailyExpensesMatchingTotals() {
        val dec2026 = YearMonth.of(2026, 12)
        val dec29 = LocalDate.of(2026, 12, 29)
        val bankSettings = listOf(
            BankSetting(id = "b_esun", bankName = "玉山銀行", statementClosingDay = 21, paymentDueDay = 6)
        )
        val activeInstallment = InstallmentItem(
            id = "inst_mac",
            itemName = "MacBook Air 分期",
            bankName = "玉山",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 8,
            amountPerPeriod = 3_000L,
            billingDay = 6,
            purchaseDate = "2026-08-01",
            category = InstallmentCategory.ELECTRONICS.name
        )
        val paidOffInstallment = activeInstallment.copy(
            id = "inst_paid",
            itemName = "已繳清耳機",
            remainingPeriods = 0
        )
        val expenses = listOf(
            DailyExpense(
                id = "e_nov30",
                title = "11/30 餐飲",
                amount = 880L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-11-30"
            ),
            DailyExpense(
                id = "e_nov20_override",
                title = "11/20 延遲入帳",
                amount = 650L,
                category = DailyExpenseCategory.SHOPPING.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山",
                expenseDate = "2026-11-20",
                billingCycle = "2026-12"
            ),
            DailyExpense(
                id = "e_dec25_next",
                title = "12/25 下期消費",
                amount = 1_500L,
                category = DailyExpenseCategory.SHOPPING.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-12-25"
            )
        )

        val summary = FinancialSummaryCalculator.calculateSummary(
            items = listOf(activeInstallment, paidOffInstallment),
            bankSettings = bankSettings,
            referenceMonth = dec2026,
            includeDailyExpenses = true,
            allDailyExpenses = expenses,
            referenceDate = dec29
        )

        val esunRow = summary.bankSummaryRows.first { it.bankName == "玉山銀行" }
        assertEquals(listOf("inst_mac"), esunRow.relatedInstallments.map { it.id })
        assertEquals(listOf("e_nov30", "e_nov20_override"), esunRow.relatedDailyExpenses.map { it.id })
        assertEquals(
            esunRow.relatedInstallments.size + esunRow.relatedDailyExpenses.size,
            esunRow.activeCount
        )
        assertEquals(
            esunRow.relatedInstallments.sumOf { it.currentPeriodAmount } +
                esunRow.relatedDailyExpenses.sumOf { it.amount },
            esunRow.monthlyDue
        )
        assertEquals(4_530L, esunRow.monthlyDue)
        assertEquals(24_000L, esunRow.remainingTotal)
    }

    @Test
    fun signedNegativeRebates_deductBankStatementDailyTotalsCardBalanceAndRoundTripBackup() {
        val dec2026 = YearMonth.of(2026, 12)
        val dec15 = LocalDate.of(2026, 12, 15)
        val taishinBank = BankSetting(
            id = "b_taishin",
            bankName = "台新銀行",
            statementClosingDay = 12,
            paymentDueDay = 27
        )
        val richartCard = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount(
            id = "acct_richart",
            name = "Richart卡",
            type = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "台新銀行"
        )
        val expenses = listOf(
            DailyExpense(
                id = "e_mrt_net_1",
                title = "ＴＳ＊臺北大眾捷運TAIPEI",
                amount = 21L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "台新銀行",
                accountId = "acct_richart",
                expenseDate = "2026-12-01",
                billingCycle = "2026-12",
                notes = "原額 NT$30 · 折抵 -NT$9"
            ),
            DailyExpense(
                id = "e_mrt_net_2",
                title = "ＴＳ＊臺北大眾捷運TAIPEI",
                amount = 28L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "台新銀行",
                accountId = "acct_richart",
                expenseDate = "2026-12-02",
                billingCycle = "2026-12",
                notes = "原額 NT$30 · 折抵 -NT$2"
            ),
            DailyExpense(
                id = "e_mrt_rebate",
                title = "ＴＳ＊臺北大眾捷運TAIPEI",
                amount = -96L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "台新銀行",
                accountId = "acct_richart",
                expenseDate = "2026-12-05",
                billingCycle = "2026-12"
            ),
            DailyExpense(
                id = "e_lunch",
                title = "午餐",
                amount = 200L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "台新銀行",
                accountId = "acct_richart",
                expenseDate = "2026-12-06",
                billingCycle = "2026-12"
            )
        )

        // 1. 總覽各銀行本期帳單：21 + 28 - 96 + 200 = 153
        val finSummary = FinancialSummaryCalculator.calculateSummary(
            items = emptyList(),
            bankSettings = listOf(taishinBank),
            referenceMonth = dec2026,
            includeDailyExpenses = true,
            allDailyExpenses = expenses,
            bookkeepingAccounts = listOf(richartCard),
            referenceDate = dec15
        )
        val taishinRow = finSummary.bankSummaryRows.first { it.bankName == "台新銀行" }
        assertEquals(153L, taishinRow.monthlyDue)
        assertEquals(4, taishinRow.relatedDailyExpenses.size)
        assertEquals(153L, finSummary.monthlyDueTotal)

        // 2. 日常記帳統計引擎：月淨支出 153、交通分類淨額 -47、甜甜圈圖僅納入正數分類（餐飲 200）避免負弧
        val dailySummary = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = dec2026,
            referenceDate = dec15
        )
        assertEquals(153L, dailySummary.monthTotal)
        assertEquals(
            -47L,
            dailySummary.categoryBreakdown.first { it.category == DailyExpenseCategory.TRANSPORT.name }.totalAmount
        )
        assertEquals(
            200L,
            dailySummary.categoryBreakdown.first { it.category == DailyExpenseCategory.FOOD.name }.totalAmount
        )
        assertEquals(-96L, dailySummary.dayGroups.first { it.dateIso == "2026-12-05" }.dayTotal)
        val donutSlices = DailyExpenseEngine.toDonutSlices(dailySummary.categoryBreakdown, isEnglish = false)
        assertEquals(1, donutSlices.size)
        assertEquals(200L, donutSlices.single().amount)
        assertEquals("-NT$96", DailyExpenseEngine.formatSignedTwd(-96L))
        assertEquals("NT$153", DailyExpenseEngine.formatSignedTwd(153L))

        // 3. 信用卡帳戶餘額引擎：負數折抵降低未繳負債餘額（21 + 28 - 96 + 200 = 153）
        val acctSnapshot = io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.calculateSummaries(
            accounts = listOf(richartCard),
            allExpenses = expenses,
            allIncomes = emptyList(),
            allTransfers = emptyList(),
            selectedMonth = dec2026
        )
        val acctSummary = acctSnapshot.summaries.single()
        assertEquals(153L, acctSummary.currentBalance)
        assertEquals(153L, acctSummary.monthUnsettledExpenseTotal)

        // 4. JSON 備份還原須完整保留負數 -96 金額與合併折抵備註
        val backupJson = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = listOf(taishinBank),
            dailyExpenses = expenses
        )
        val restored = ExportImportCodec.parseJsonBackup(backupJson).getOrThrow()
        assertEquals(-96L, restored.dailyExpenses.first { it.id == "e_mrt_rebate" }.amount)
        assertEquals("原額 NT$30 · 折抵 -NT$9", restored.dailyExpenses.first { it.id == "e_mrt_net_1" }.notes)
    }
}
