package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.ReminderScheduleEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.CharitySortOption
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

/**
 * 檔案層級：Unit Test / 愛心公益引擎、儀表板財務隔離、備份匯出與圓夢小精靈整合測試
 * 套用模式：Robolectric JVM Unit Test（支援 org.json.JSONObject，快速驗證排程與帳務邊界條件）
 *
 * 為什麼這樣設計（Why）：
 * 愛心公益涵蓋跨年週期（月／季／年）、大小月與閏年 2/29 扣款日收斂、中途調額歷程不回溯、
 * 暫停／復捐區間排除、連續行善月數寬限期、總覽開關隔離負債公式、JSON v4 / `.ics` 匯出與 AI 上下文串接。
 * 透過本地 JVM 單元測試鎖定每一項數學不變量，可確保未來重構或調整 UI 時絕不引入帳務誤差。
 */
@RunWith(RobolectricTestRunner::class)
class CharityDonationEngineTest {

    @Test
    fun monthlyQuarterlyYearlySchedulesAndMonthEndClampingWorkAccurately() {
        val monthlyEndOfMonth = CharityDonation(
            id = "c_month_31",
            organizationName = "家扶基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 500L,
            startDate = "2026-01-31",
            deductionDay = 31
        )
        // 2026 年 1 月～4 月：應分別落在 1/31、2/28（平年收斂）、3/31、4/30
        val occurrences2026 = CharityDonationEngine.generateRealizedOccurrences(
            donation = monthlyEndOfMonth,
            throughDate = LocalDate.of(2026, 4, 30)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30)
            ),
            occurrences2026.map { it.date }
        )

        // 閏年 2028 年 2 月應正確落在 2/29
        assertEquals(
            LocalDate.of(2028, 2, 29),
            CharityDonationEngine.effectiveDeductionDate(YearMonth.of(2028, 2), 31)
        )

        // 每季捐款（起捐 2026-01-15）：1、4、7、10 月扣款
        val quarterly = CharityDonation(
            id = "c_quarter",
            organizationName = "台灣世界展望會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.QUARTERLY,
            amount = 1500L,
            startDate = "2026-01-15",
            deductionDay = 15
        )
        val qOccurrences = CharityDonationEngine.generateRealizedOccurrences(
            donation = quarterly,
            throughDate = LocalDate.of(2026, 12, 31)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 15),
                LocalDate.of(2026, 4, 15),
                LocalDate.of(2026, 7, 15),
                LocalDate.of(2026, 10, 15)
            ),
            qOccurrences.map { it.date }
        )
        assertEquals(0L, CharityDonationEngine.scheduledRecurringAmountInMonth(quarterly, YearMonth.of(2026, 5)))
        assertEquals(1500L, CharityDonationEngine.scheduledRecurringAmountInMonth(quarterly, YearMonth.of(2026, 7)))
        assertEquals(500L, CharityDonationEngine.monthlyEquivalentAmount(quarterly, YearMonth.of(2026, 5)))

        // 每年捐款（起捐 2025-03-10）：2025-03-10、2026-03-10
        val yearly = CharityDonation(
            id = "c_year",
            organizationName = "伊甸基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.YEARLY,
            amount = 12000L,
            startDate = "2025-03-10",
            deductionDay = 10
        )
        val yOccurrences = CharityDonationEngine.generateRealizedOccurrences(
            donation = yearly,
            throughDate = LocalDate.of(2026, 12, 31)
        )
        assertEquals(2, yOccurrences.size)
        assertEquals(1000L, CharityDonationEngine.monthlyEquivalentAmount(yearly, YearMonth.of(2026, 6)))
        assertEquals(
            LocalDate.of(2027, 3, 10),
            CharityDonationEngine.nextDeductionDate(yearly, LocalDate.of(2026, 4, 1))
        )
    }

    @Test
    fun midStreamAmountAdjustmentPreservesHistoricalMonthsAndPriorTaxYear() {
        val initial = CharityDonation(
            id = "c_adjust",
            organizationName = "喜憨兒基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 500L,
            startDate = "2025-10-10",
            deductionDay = 10
        )
        // 自 2026-02 起調整為每月 1,000 元，應自動保留 2025-10 起之 500 元歷史基準
        val adjusted = CharityDonationEngine.applyAmountAdjustment(
            donation = initial,
            newAmount = 1000L,
            effectiveYearMonth = YearMonth.of(2026, 2),
            note = "加薪後加碼"
        )

        val realized = CharityDonationEngine.generateRealizedOccurrences(
            donation = adjusted,
            throughDate = LocalDate.of(2026, 3, 20)
        )
        // 2025-10, 11, 12（各 500）+ 2026-01（500）+ 2026-02, 03（各 1000）= 4,000
        assertEquals(6, realized.size)
        assertEquals(4000L, realized.sumOf { it.amount })

        val tax2025 = CharityDonationEngine.calculateAnnualTaxSummary(realized, 2025)
        val tax2026 = CharityDonationEngine.calculateAnnualTaxSummary(realized, 2026)
        assertEquals(1500L, tax2025.totalAmount)
        assertEquals(2500L, tax2026.totalAmount)
    }

    @Test
    fun pauseAndResumeIntervalsExcludePausedMonthsWhileKeepingHistoricalTotals() {
        val base = CharityDonation(
            id = "c_pause",
            organizationName = "兒福聯盟",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 600L,
            startDate = "2026-01-15",
            deductionDay = 15
        )
        // 2026-03-01 暫停 -> 2026-05-01 復捐：應跳過 3 月與 4 月
        val paused = CharityDonationEngine.pauseDonation(base, pauseDate = LocalDate.of(2026, 3, 1))
        assertEquals(CharityDonationStatus.PAUSED, paused.status)
        assertNull(CharityDonationEngine.nextDeductionDate(paused, LocalDate.of(2026, 3, 10)))
        assertEquals(0L, CharityDonationEngine.scheduledRecurringAmountInMonth(paused, YearMonth.of(2026, 3)))

        val resumed = CharityDonationEngine.resumeDonation(paused, resumeDate = LocalDate.of(2026, 5, 1))
        assertEquals(CharityDonationStatus.ACTIVE, resumed.status)
        assertNull(resumed.pausedSince)
        assertEquals(1, resumed.pauseIntervals.size)

        val realized = CharityDonationEngine.generateRealizedOccurrences(
            donation = resumed,
            throughDate = LocalDate.of(2026, 6, 20)
        )
        // 實際扣款：1/15、2/15、5/15、6/15（共 4 期 = 2,400）
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 15),
                LocalDate.of(2026, 2, 15),
                LocalDate.of(2026, 5, 15),
                LocalDate.of(2026, 6, 15)
            ),
            realized.map { it.date }
        )
        assertEquals(2400L, realized.sumOf { it.amount })
    }

    @Test
    fun streakCalculationSupportsGraceAnchorBeforeCurrentMonthDeductionDay() {
        val monthly = CharityDonation(
            id = "c_streak",
            organizationName = "創世基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 300L,
            startDate = "2026-01-25",
            deductionDay = 25
        )
        // 今日為 2026-04-05（4 月扣款日 4/25 尚未到達），但 1、2、3 月皆已扣款 -> 連續月數仍應為 3
        val portfolioBeforeDue = CharityDonationEngine.calculatePortfolio(
            donations = listOf(monthly),
            selectedYear = 2026,
            referenceDate = LocalDate.of(2026, 4, 5)
        )
        assertEquals(3, portfolioBeforeDue.currentStreakMonths)
        assertEquals(3, portfolioBeforeDue.longestStreakMonths)

        // 若隔月都沒有扣款（來到 2026-06-05，且在 4 月初暫停至今），連續月數歸零但歷史最長維持 3
        val pausedLater = CharityDonationEngine.pauseDonation(monthly, LocalDate.of(2026, 4, 1))
        val portfolioBroken = CharityDonationEngine.calculatePortfolio(
            donations = listOf(pausedLater),
            selectedYear = 2026,
            referenceDate = LocalDate.of(2026, 6, 5)
        )
        assertEquals(0, portfolioBroken.currentStreakMonths)
        assertEquals(3, portfolioBroken.longestStreakMonths)
    }

    @Test
    fun financialSummaryToggleAddsToMonthlyDueAndBanksWithoutPollutingDebtMetrics() {
        val installment = InstallmentItem(
            id = "inst_1",
            itemName = "降噪耳機",
            bankName = "玉山銀行",
            totalAmount = 12000L,
            totalPeriods = 12,
            remainingPeriods = 6,
            amountPerPeriod = 1000L,
            firstPeriodAmount = 1000L,
            billingDay = 15,
            purchaseDate = "2026-01-01",
            category = InstallmentCategory.ELECTRONICS.name
        )
        val bankSettings = listOf(
            BankSetting(id = "b1", bankName = "玉山銀行", statementClosingDay = 12, paymentDueDay = 27)
        )
        val bankCharity = CharityDonation(
            id = "c_esun",
            organizationName = "家扶基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 700L,
            startDate = "2026-01-15",
            deductionDay = 15,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行"
        )
        val otherCharity = CharityDonation(
            id = "c_other",
            organizationName = "浪浪動物協會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 300L,
            startDate = "2026-01-20",
            deductionDay = 20,
            paymentMethod = CharityPaymentMethod.OTHER,
            bankName = ""
        )
        val charityPortfolio = CharityDonationEngine.calculatePortfolio(
            donations = listOf(bankCharity, otherCharity),
            selectedYear = 2026,
            referenceDate = LocalDate.of(2026, 6, 10)
        )

        val offSummary = FinancialSummaryCalculator.calculateSummary(
            items = listOf(installment),
            bankSettings = bankSettings,
            referenceMonth = YearMonth.of(2026, 6),
            charityPortfolio = charityPortfolio,
            includeDonations = false,
            otherCharityBankLabel = "其他愛心扣款"
        )
        val onSummary = FinancialSummaryCalculator.calculateSummary(
            items = listOf(installment),
            bankSettings = bankSettings,
            referenceMonth = YearMonth.of(2026, 6),
            charityPortfolio = charityPortfolio,
            includeDonations = true,
            otherCharityBankLabel = "其他愛心扣款"
        )

        // 開啟併入後：本月應繳增加 700 + 300 = 1,000，且銀行彙整正確歸戶
        assertEquals(1000L, offSummary.monthlyDueTotal)
        assertEquals(2000L, onSummary.monthlyDueTotal)
        assertEquals(
            1700L,
            onSummary.bankSummaryRows.first { it.bankName == "玉山銀行" }.monthlyDue
        )
        assertEquals(
            300L,
            onSummary.bankSummaryRows.first { it.bankName == "其他愛心扣款" }.monthlyDue
        )

        // 關鍵不變量：剩餘總欠款、總清償進度、預估繳清月份與進行中負債筆數絕對不受慈善捐款影響
        assertEquals(offSummary.remainingDebtTotal, onSummary.remainingDebtTotal)
        assertEquals(offSummary.overallProgress, onSummary.overallProgress, 0.0001f)
        assertEquals(offSummary.estimatedPayoffMonth, onSummary.estimatedPayoffMonth)
        assertEquals(offSummary.activeCount, onSummary.activeCount)
    }

    @Test
    fun exportImportCodecPreservesCharityDonationsInJsonV4AndGeneratesIcsEvents() {
        val activeQuarterly = CharityDonationEngine.applyAmountAdjustment(
            donation = CharityDonation(
                id = "c_q1",
                organizationName = "無國界醫生",
                kind = CharityDonationKind.RECURRING,
                frequency = CharityDonationFrequency.QUARTERLY,
                amount = 1500L,
                startDate = "2026-01-15",
                deductionDay = 15,
                paymentMethod = CharityPaymentMethod.CREDIT_CARD,
                bankName = "台新銀行",
                reminderEnabled = true,
                notes = "醫療援助"
            ),
            newAmount = 2000L,
            effectiveYearMonth = YearMonth.of(2026, 4),
            note = "第二季調整"
        )
        val pausedMonthly = CharityDonationEngine.pauseDonation(
            CharityDonation(
                id = "c_p1",
                organizationName = "已暫停機構",
                kind = CharityDonationKind.RECURRING,
                frequency = CharityDonationFrequency.MONTHLY,
                amount = 500L,
                startDate = "2026-01-10",
                deductionDay = 10,
                reminderEnabled = true
            ),
            pauseDate = LocalDate.of(2026, 3, 1)
        )
        val oneTime = CharityDonation(
            id = "c_o1",
            organizationName = "單筆急難救助",
            kind = CharityDonationKind.ONE_TIME,
            frequency = CharityDonationFrequency.ONE_TIME,
            amount = 1000L,
            startDate = "2026-05-01",
            status = CharityDonationStatus.COMPLETED,
            reminderEnabled = false
        )

        val json = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            mortgages = emptyList(),
            charityDonations = listOf(activeQuarterly, pausedMonthly, oneTime)
        )
        val restored = ExportImportCodec.parseJsonBackup(json).getOrThrow()
        assertEquals(3, restored.charityDonations.size)
        val restoredQ = restored.charityDonations.first { it.id == "c_q1" }
        assertEquals(2000L, restoredQ.amount)
        assertEquals(2, restoredQ.amountHistory.size)
        val restoredP = restored.charityDonations.first { it.id == "c_p1" }
        assertEquals(CharityDonationStatus.PAUSED, restoredP.status)
        assertEquals("2026-03-01", restoredP.pausedSince)

        // .ics 僅應輸出進行中且開啟提醒的常態捐款，含每季 RRULE 與對應 VALARM
        val ics = ExportImportCodec.toIcsCalendar(
            items = emptyList(),
            bankSettings = emptyList(),
            today = LocalDate.of(2026, 4, 1),
            reminderLeadDays = setOf(ReminderLeadDay.THREE_DAYS_BEFORE, ReminderLeadDay.ON_DUE_DAY),
            charityDonations = listOf(activeQuarterly, pausedMonthly, oneTime)
        )
        assertTrue(ics.contains("UID:charity-c_q1@dream-bar.app"))
        assertTrue(ics.contains("RRULE:FREQ=MONTHLY;INTERVAL=3"))
        assertTrue(ics.contains("SUMMARY:[愛心捐款] 無國界醫生（台新銀行） (NT$2000)"))
        assertTrue(ics.contains("TRIGGER:-P3D"))
        assertTrue(ics.contains("TRIGGER:PT0S"))
        assertFalse(ics.contains("charity-c_p1"))
        assertFalse(ics.contains("charity-c_o1"))
    }

    @Test
    fun spriteLedgerContextBuilderIncludesCharityDigestUpcomingAlertAndCashflowOutflow() {
        val quarterly = CharityDonation(
            id = "c_ai_1",
            organizationName = "台灣世界展望會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.QUARTERLY,
            amount = 1500L,
            startDate = "2026-01-15",
            deductionDay = 15,
            bankName = "玉山銀行"
        )
        val today = LocalDate.of(2026, 4, 13) // 2 天後為 4/15 扣款日，應命中 5 日預警
        val charityPortfolio = CharityDonationEngine.calculatePortfolio(
            donations = listOf(quarterly),
            selectedYear = 2026,
            referenceDate = today
        )
        val input = SpriteRawLedgerInput(
            allInstallments = listOf(
                io.github.bojiunwang.dreambar.domain.model.InstallmentItem(
                    id = "inst-charity-test",
                    itemName = "分期",
                    bankName = "玉山銀行",
                    totalAmount = 18000L,
                    totalPeriods = 6,
                    remainingPeriods = 6,
                    amountPerPeriod = 3000L,
                    billingDay = 25,
                    purchaseDate = "2026-04-01",
                    category = "OTHER"
                )
            ),
            allDailyExpenses = emptyList(),
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = emptyList(),
            charityDonations = listOf(quarterly),
            incomeRecords = listOf(
                io.github.bojiunwang.dreambar.domain.model.IncomeRecord(
                    id = "inc-charity-test",
                    title = "本業薪資",
                    category = io.github.bojiunwang.dreambar.domain.model.IncomeCategory.SALARY.name,
                    kind = io.github.bojiunwang.dreambar.domain.model.IncomeKind.FIXED_MONTHLY,
                    amount = 50000L,
                    receivedDate = "2026-04-01"
                )
            )
        )
        val scope = SpriteAnalysisScope.defaultCurrentMonth(YearMonth.from(today))
        val analysis = SpriteScopeAggregationEngine.aggregate(input, scope, today)
        val bundle = DebtInsightTriggerEngine.analyze(analysis, input, AppLanguage.ZH_TW)
        val digest = SpriteLedgerContextBuilder.buildScopedDigest(analysis, bundle, AppLanguage.ZH_TW)

        // 2026-04 季繳愛心應於 4/15 落帳 1,500；確認有納入本月總支出與摘要
        assertTrue(analysis.monthlyRows.first().charityOutflow == 1500L)
        assertTrue(digest.contains("1,500"))
        assertTrue(digest.contains("[Tier 1: Scope KPIs & Accounting Manifest]"))
    }

    @Test
    fun customMonthsScheduleComputesOccurrencesNextDateBackupAndIcsCorrectly() {
        val custom = CharityDonation(
            id = "c_custom_1",
            organizationName = "兒福聯盟",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.CUSTOM_MONTHS,
            customMonths = listOf(12, 1, 8, 8), // 未排序且重複，驗證自動正規化為 [1, 8, 12]
            amount = 1200L,
            startDate = "2026-01-10",
            deductionDay = 20,
            paymentMethod = CharityPaymentMethod.BANK_TRANSFER,
            bankName = "玉山銀行",
            reminderEnabled = true
        )

        assertEquals(listOf(1, 8, 12), custom.normalizedCustomMonths)
        assertEquals(3600L, custom.estimatedAnnualAmount)
        assertEquals(300L, CharityDonationEngine.monthlyEquivalentAmount(custom))
        assertEquals("1、8、12 月", CharityDonationEngine.formatCustomMonthsSummary(custom.normalizedCustomMonths, isEnglish = false))
        assertEquals("Jan, Aug, Dec", CharityDonationEngine.formatCustomMonthsSummary(custom.normalizedCustomMonths, isEnglish = true))

        // 截至 2026-09-01 僅應實現 1/20 與 8/20 兩筆
        val occurrences = CharityDonationEngine.generateRealizedOccurrences(custom, LocalDate.of(2026, 9, 1))
        assertEquals(
            listOf(LocalDate.of(2026, 1, 20), LocalDate.of(2026, 8, 20)),
            occurrences.map { it.date }
        )

        // 下次扣款日：2026-09-01 → 2026-12-20；2026-12-21 → 跨年至 2027-01-20
        assertEquals(LocalDate.of(2026, 12, 20), CharityDonationEngine.nextDeductionDate(custom, LocalDate.of(2026, 9, 1)))
        assertEquals(LocalDate.of(2027, 1, 20), CharityDonationEngine.nextDeductionDate(custom, LocalDate.of(2026, 12, 21)))

        // 當月預定扣款僅於 1、8、12 月計入
        assertEquals(1200L, CharityDonationEngine.scheduledRecurringAmountInMonth(custom, YearMonth.of(2026, 8)))
        assertEquals(0L, CharityDonationEngine.scheduledRecurringAmountInMonth(custom, YearMonth.of(2026, 9)))

        // JSON 備份還原保留 customMonths
        val json = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            mortgages = emptyList(),
            charityDonations = listOf(custom)
        )
        val restored = ExportImportCodec.parseJsonBackup(json).getOrThrow().charityDonations.single()
        assertEquals(CharityDonationFrequency.CUSTOM_MONTHS, restored.frequency)
        assertEquals(listOf(1, 8, 12), restored.normalizedCustomMonths)

        // .ics 匯出輸出標準 RFC 5545 FREQ=YEARLY;BYMONTH=1,8,12
        val ics = ExportImportCodec.toIcsCalendar(
            items = emptyList(),
            bankSettings = emptyList(),
            today = LocalDate.of(2026, 9, 1),
            reminderLeadDays = setOf(ReminderLeadDay.ON_DUE_DAY),
            charityDonations = listOf(custom)
        )
        assertTrue(ics.contains("RRULE:FREQ=YEARLY;BYMONTH=1,8,12"))
        assertTrue(ics.contains("DTSTART:20261220T090000"))
    }

    @Test
    fun creditCardCharitySyncsDeductionDayToBankSettingAcrossPortfolioRemindersAndIcs() {
        val bankSettings = listOf(
            BankSetting(
                id = "b_esun",
                bankName = "玉山銀行",
                statementClosingDay = 10,
                paymentDueDay = 25
            )
        )
        val creditCardDonation = CharityDonation(
            id = "c_cc_sync",
            organizationName = "家扶基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 1000L,
            startDate = "2026-01-05",
            deductionDay = 5, // 故意設成與銀行不同的舊值，驗證引擎強制跟隨銀行信用卡扣款日 25 號
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            reminderEnabled = true
        )
        val transferDonation = CharityDonation(
            id = "c_transfer_keep",
            organizationName = "創世基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 600L,
            startDate = "2026-01-05",
            deductionDay = 8, // 銀行轉帳不應跟隨信用卡扣款日
            paymentMethod = CharityPaymentMethod.BANK_TRANSFER,
            bankName = "玉山銀行",
            reminderEnabled = true
        )

        val portfolio = CharityDonationEngine.calculatePortfolio(
            donations = listOf(creditCardDonation, transferDonation),
            selectedYear = 2026,
            referenceDate = LocalDate.of(2026, 4, 10),
            bankSettings = bankSettings
        )
        val ccComputed = portfolio.items.first { it.donation.id == "c_cc_sync" }
        val transferComputed = portfolio.items.first { it.donation.id == "c_transfer_keep" }

        assertEquals(25, ccComputed.donation.deductionDay)
        assertEquals(LocalDate.of(2026, 4, 25), ccComputed.nextDeductionDate)
        assertEquals(8, transferComputed.donation.deductionDay)
        assertEquals(LocalDate.of(2026, 5, 8), transferComputed.nextDeductionDate)

        // 提醒排程應於 4/25（玉山信用卡繳款日）觸發並與玉山分期歸在同一組通知
        val installment = InstallmentItem(
            id = "inst_esun_1",
            itemName = "耳機",
            bankName = "玉山銀行",
            totalAmount = 6000L,
            totalPeriods = 6,
            remainingPeriods = 3,
            amountPerPeriod = 1000L,
            billingDay = 25,
            purchaseDate = "2026-01-01",
            category = InstallmentCategory.ELECTRONICS.name,
            reminderEnabled = true
        )
        val remindersOn25 = ReminderScheduleEngine.groupDueRemindersByBank(
            installments = listOf(installment),
            bankSettings = bankSettings,
            charityDonations = listOf(creditCardDonation, transferDonation),
            today = LocalDate.of(2026, 4, 25),
            enabledLeadDays = setOf(ReminderLeadDay.ON_DUE_DAY),
            unspecifiedBankLabel = "未指定銀行",
            charityFallbackGroupLabel = "愛心公益"
        )
        assertEquals(1, remindersOn25.size)
        assertEquals("玉山銀行", remindersOn25.single().bankName)
        assertEquals("2026-04-25", remindersOn25.single().dueDateIso)
        assertEquals(2, remindersOn25.single().entryCount)
        assertEquals(2000L, remindersOn25.single().totalAmount)

        // .ics 匯出亦應以 4/25 作為起始扣款日
        val ics = ExportImportCodec.toIcsCalendar(
            items = emptyList(),
            bankSettings = bankSettings,
            today = LocalDate.of(2026, 4, 10),
            reminderLeadDays = setOf(ReminderLeadDay.ON_DUE_DAY),
            charityDonations = listOf(creditCardDonation)
        )
        assertTrue(ics.contains("DTSTART:20260425T090000"))
    }

    @Test
    fun sortPortfolioItemsCoversAllFiveOptionsWithGlobalComparisonAndStableTieBreakers() {
        val referenceDate = LocalDate.of(2026, 4, 10)

        // 1. 進行中常態：下次扣款 4/20，定額 500，自 2025/05/20 起共累積 11 期 = 5,500
        val activeSoonSmall = CharityDonation(
            id = "c_active_soon",
            organizationName = "陽光基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 500L,
            startDate = "2025-05-20",
            deductionDay = 20,
            status = CharityDonationStatus.ACTIVE,
            paymentMethod = CharityPaymentMethod.BANK_TRANSFER
        )
        // 2. 進行中常態：下次扣款 4/12（最近），定額 1,000，自 2026/02/12 起共累積 2 期 = 2,000
        val activeEarliest = CharityDonation(
            id = "c_active_earliest",
            organizationName = "家扶基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 1000L,
            startDate = "2026-02-12",
            deductionDay = 12,
            status = CharityDonationStatus.ACTIVE,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD
        )
        // 3. 已暫停常態：無下次扣款日，定額 2,000，2025/01/05 ~ 2026/01/01 共 12 期 = 24,000（累積最高）
        val pausedHighCumulative = CharityDonation(
            id = "c_paused_cum",
            organizationName = "世界展望會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 2000L,
            startDate = "2025-01-05",
            deductionDay = 5,
            status = CharityDonationStatus.PAUSED,
            pausedSince = "2026-01-01",
            paymentMethod = CharityPaymentMethod.CREDIT_CARD
        )
        // 4. 單筆捐款：無下次扣款日，單次 5,000（單次最高），日期 2026/04/08（最新）
        val oneTimeHighAmountNewest = CharityDonation(
            id = "c_onetime_high",
            organizationName = "創世基金會",
            kind = CharityDonationKind.ONE_TIME,
            frequency = CharityDonationFrequency.ONE_TIME,
            amount = 5000L,
            startDate = "2026-04-08",
            status = CharityDonationStatus.COMPLETED,
            paymentMethod = CharityPaymentMethod.BANK_TRANSFER
        )
        // 5. 單筆捐款：同日同額次要排序驗證（名稱字母/字元序較後）
        val oneTimeSameAmountTie = CharityDonation(
            id = "c_onetime_tie",
            organizationName = "勵馨基金會",
            kind = CharityDonationKind.ONE_TIME,
            frequency = CharityDonationFrequency.ONE_TIME,
            amount = 5000L,
            startDate = "2026-04-08",
            status = CharityDonationStatus.COMPLETED,
            paymentMethod = CharityPaymentMethod.OTHER
        )

        val portfolio = CharityDonationEngine.calculatePortfolio(
            donations = listOf(
                oneTimeSameAmountTie,
                pausedHighCumulative,
                activeSoonSmall,
                oneTimeHighAmountNewest,
                activeEarliest
            ),
            selectedYear = 2026,
            referenceDate = referenceDate
        )

        // DEFAULT：進行中常態優先（依下次扣款日由近到遠）→ 已暫停 → 單筆（同日依機構名稱穩定排序）
        assertEquals(
            listOf("c_active_earliest", "c_active_soon", "c_paused_cum", "c_onetime_high", "c_onetime_tie"),
            CharityDonationEngine.sortPortfolioItems(portfolio.items, CharitySortOption.DEFAULT).map { it.donation.id }
        )

        // NEXT_DEDUCTION_ASC：有下次扣款日者由近到遠；無下次扣款日者排後方並依捐款日由新到舊
        assertEquals(
            listOf("c_active_earliest", "c_active_soon", "c_onetime_high", "c_onetime_tie", "c_paused_cum"),
            CharityDonationEngine.sortPortfolioItems(portfolio.items, CharitySortOption.NEXT_DEDUCTION_ASC).map { it.donation.id }
        )

        // AMOUNT_DESC：跨狀態全局依單次／定額金額由高到低（5000 -> 5000 -> 2000 -> 1000 -> 500）
        assertEquals(
            listOf("c_onetime_high", "c_onetime_tie", "c_paused_cum", "c_active_earliest", "c_active_soon"),
            CharityDonationEngine.sortPortfolioItems(portfolio.items, CharitySortOption.AMOUNT_DESC).map { it.donation.id }
        )

        // CUMULATIVE_DESC：跨狀態全局依累積總額由高到低（24000 -> 5500 -> 5000 -> 5000 -> 2000）
        assertEquals(
            listOf("c_paused_cum", "c_active_soon", "c_onetime_high", "c_onetime_tie", "c_active_earliest"),
            CharityDonationEngine.sortPortfolioItems(portfolio.items, CharitySortOption.CUMULATIVE_DESC).map { it.donation.id }
        )

        // START_DATE_DESC：跨狀態全局依捐款／起捐日由新到舊（2026-04-08 -> 2026-02-12 -> 2025-05-20 -> 2025-01-05）
        assertEquals(
            listOf("c_onetime_high", "c_onetime_tie", "c_active_earliest", "c_active_soon", "c_paused_cum"),
            CharityDonationEngine.sortPortfolioItems(portfolio.items, CharitySortOption.START_DATE_DESC).map { it.donation.id }
        )
    }
}
