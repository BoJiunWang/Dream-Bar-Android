package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * 檔案層級：Unit Test / 多元收入來源與自訂收入類別引擎、JSON v5 備份還原與 AI 上下文驗證
 * 套用模式：Robolectric JVM Unit Test（支援 org.json.JSONObject，快速驗證收入引擎與備份還原）
 *
 * 為什麼這樣設計（Why）：
 * 完整涵蓋「每月固定收入／單筆不定期獎金」彙總邏輯、暫停固定來源過濾、單筆獎金併入負擔比開關、
 * 自訂收入類別新增／更名／刪除驗證與連帶回寫、舊版單一月預算一次性遷移、JSON v5／v4 向下相容備份還原，
 * 以及圓夢小精靈 AI 上下文與帳本指紋變更偵測，確保核心財務試算零回歸。
 */
@RunWith(RobolectricTestRunner::class)
class IncomeManagementEngineTest {

    private val refDate = LocalDate.of(2026, 12, 14)

    @Test
    fun `summarize separates active fixed income, paused fixed income, current month bonus, and YTD bonus`() {
        val records = listOf(
            IncomeRecord(
                id = "inc_1",
                title = "軟體工程師月薪",
                amount = 65_000L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = IncomeCategory.SALARY.name,
                receivedDate = "2026-12-01",
                active = true
            ),
            IncomeRecord(
                id = "inc_2",
                title = "週末咖啡廳打工",
                amount = 12_000L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = IncomeCategory.PART_TIME.name,
                receivedDate = "2026-12-01",
                active = true
            ),
            IncomeRecord(
                id = "inc_3",
                title = "暫停的家教兼職",
                amount = 8_000L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = "家教兼職",
                receivedDate = "2026-12-01",
                active = false
            ),
            IncomeRecord(
                id = "inc_4",
                title = "12 月績效獎金",
                amount = 20_000L,
                kind = IncomeKind.ONE_TIME_BONUS,
                category = IncomeCategory.BONUS.name,
                receivedDate = "2026-12-05"
            ),
            IncomeRecord(
                id = "inc_5",
                title = "年終獎金（年初領）",
                amount = 120_000L,
                kind = IncomeKind.ONE_TIME_BONUS,
                category = IncomeCategory.YEAR_END_BONUS.name,
                receivedDate = "2026-01-25"
            ),
            IncomeRecord(
                id = "inc_6",
                title = "去年三節獎金",
                amount = 10_000L,
                kind = IncomeKind.ONE_TIME_BONUS,
                category = IncomeCategory.BONUS.name,
                receivedDate = "2025-09-10"
            )
        )

        val fixedOnly = IncomeEngine.summarize(
            records = records,
            includeBonusInBurdenRatio = false,
            referenceDate = refDate
        )
        assertEquals(77_000L, fixedOnly.fixedMonthlyTotal)
        assertEquals(2, fixedOnly.activeFixedCount)
        assertEquals(1, fixedOnly.pausedFixedCount)
        assertEquals(20_000L, fixedOnly.currentMonthBonusTotal)
        assertEquals(140_000L, fixedOnly.currentYearBonusTotal)
        assertEquals(77_000L, fixedOnly.effectiveMonthlyIncome)
        assertTrue(fixedOnly.hasCurrentMonthBonus)
        assertTrue(fixedOnly.hasAnyIncome)

        val withBonus = IncomeEngine.summarize(
            records = records,
            includeBonusInBurdenRatio = true,
            referenceDate = refDate
        )
        assertEquals(97_000L, withBonus.effectiveMonthlyIncome)

        val burdenOff = IncomeEngine.calculateBurdenPercent(38_500L, fixedOnly.effectiveMonthlyIncome)
        val burdenOn = IncomeEngine.calculateBurdenPercent(38_500L, withBonus.effectiveMonthlyIncome)
        assertEquals(50, burdenOff)
        assertEquals(39, burdenOn)
        assertNull(IncomeEngine.calculateBurdenPercent(10_000L, 0L))
    }

    @Test
    fun `validateCategoryName enforces empty, max length, builtin alias, duplicate, limit, and rename exclusion`() {
        val existing = listOf("外送兼職", "接案設計")

        assertEquals(
            IncomeCategoryValidationResult.Empty,
            IncomeEngine.validateCategoryName("   ", existing)
        )
        assertEquals(
            IncomeCategoryValidationResult.TooLong,
            IncomeEngine.validateCategoryName("a".repeat(IncomeCategory.MAX_CATEGORY_LENGTH + 1), existing)
        )
        assertEquals(
            IncomeCategoryValidationResult.DuplicateBuiltin,
            IncomeEngine.validateCategoryName("本業薪資", existing)
        )
        assertEquals(
            IncomeCategoryValidationResult.DuplicateBuiltin,
            IncomeEngine.validateCategoryName("Part-time", existing)
        )
        assertEquals(
            IncomeCategoryValidationResult.DuplicateBuiltin,
            IncomeEngine.validateCategoryName("SALARY", existing)
        )
        assertEquals(
            IncomeCategoryValidationResult.DuplicateCustom,
            IncomeEngine.validateCategoryName("外送兼職", existing)
        )
        // 更名時允許排除自己本身（例如僅修改大小寫或空白）
        assertEquals(
            IncomeCategoryValidationResult.Valid("外送兼職"),
            IncomeEngine.validateCategoryName("  外送兼職  ", existing, excludeExistingName = "外送兼職")
        )
        assertEquals(
            IncomeCategoryValidationResult.Valid("家教"),
            IncomeEngine.validateCategoryName(" 家教 ", existing)
        )

        val fullList = (1..IncomeEngine.MAX_CUSTOM_CATEGORIES).map { "自訂類別$it" }
        assertEquals(
            IncomeCategoryValidationResult.LimitReached,
            IncomeEngine.validateCategoryName("超額類別", fullList)
        )
        // 達到上限時，更名既有類別仍應放行
        assertEquals(
            IncomeCategoryValidationResult.Valid("更名後類別"),
            IncomeEngine.validateCategoryName("更名後類別", fullList, excludeExistingName = "自訂類別1")
        )
    }

    @Test
    fun `category rename cascades to records and delete safely reassigns records to OTHER preserving amounts`() {
        val records = listOf(
            IncomeRecord(
                id = "r1",
                title = "週末跑單",
                amount = 8_500L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = "外送兼職",
                receivedDate = "2026-12-01"
            ),
            IncomeRecord(
                id = "r2",
                title = "平日月薪",
                amount = 55_000L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = IncomeCategory.SALARY.name,
                receivedDate = "2026-12-01"
            )
        )

        val renamed = IncomeEngine.recordsAffectedByCategoryRename(
            records = records,
            oldCategory = "外送兼職",
            newCategory = "UberEats 兼職",
            nowMillis = 2_000L
        )
        assertEquals(1, renamed.size)
        assertEquals("r1", renamed.first().id)
        assertEquals("UberEats 兼職", renamed.first().category)
        assertEquals(8_500L, renamed.first().amount)
        assertEquals(2_000L, renamed.first().updatedAt)

        val deleted = IncomeEngine.recordsAffectedByCategoryDelete(
            records = records,
            deletedCategory = "外送兼職",
            nowMillis = 3_000L
        )
        assertEquals(1, deleted.size)
        assertEquals("r1", deleted.first().id)
        assertEquals(IncomeCategory.OTHER.name, deleted.first().category)
        assertEquals(8_500L, deleted.first().amount)
        assertEquals(3_000L, deleted.first().updatedAt)
    }

    @Test
    fun `createLegacyMigratedSalary converts legacy single monthly budget into fixed salary record`() {
        val zh = IncomeEngine.createLegacyMigratedSalary(legacyMonthlyBudget = 62_000L, isEnglish = false)
        assertEquals(IncomeKind.FIXED_MONTHLY, zh.kind)
        assertEquals(IncomeCategory.SALARY.name, zh.category)
        assertEquals(62_000L, zh.amount)
        assertEquals(IncomeCategory.SALARY.zhLabel, zh.title)
        assertTrue(zh.active)

        val en = IncomeEngine.createLegacyMigratedSalary(legacyMonthlyBudget = 62_000L, isEnglish = true)
        assertEquals(IncomeCategory.SALARY.enLabel, en.title)
    }

    @Test
    fun `JSON v5 backup round-trip preserves incomeRecords and customIncomeCategories while v4 stays compatible`() {
        val records = listOf(
            IncomeRecord(
                id = "inc_a",
                title = "本業月薪",
                amount = 60_000L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = IncomeCategory.SALARY.name,
                receivedDate = "2026-12-01",
                active = true,
                notes = "每月 5 號入帳"
            ),
            IncomeRecord(
                id = "inc_b",
                title = "週末家教",
                amount = 15_000L,
                kind = IncomeKind.ONE_TIME_BONUS,
                category = "家教兼職",
                receivedDate = "2026-12-10",
                active = true
            )
        )
        val jsonV5 = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            mortgages = emptyList(),
            charityDonations = emptyList(),
            incomeRecords = records,
            customIncomeCategories = listOf("家教兼職", "接案設計")
        )
        assertTrue(jsonV5.contains("\"version\": 5"))

        val parsedV5 = ExportImportCodec.parseJsonBackup(jsonV5).getOrThrow()
        assertEquals(2, parsedV5.incomeRecords.size)
        assertEquals("inc_a", parsedV5.incomeRecords[0].id)
        assertEquals(60_000L, parsedV5.incomeRecords[0].amount)
        assertEquals(IncomeKind.FIXED_MONTHLY, parsedV5.incomeRecords[0].kind)
        assertEquals("家教兼職", parsedV5.incomeRecords[1].category)
        assertEquals("2026-12-10", parsedV5.incomeRecords[1].receivedDate)
        assertEquals(listOf("家教兼職", "接案設計"), parsedV5.customIncomeCategories)

        // 向下相容舊版 v4（無 incomeRecords 與 customIncomeCategories 欄位）
        val legacyV4 = """{"version":4,"bankSettings":[],"installments":[],"mortgages":[],"charityDonations":[]}"""
        val parsedV4 = ExportImportCodec.parseJsonBackup(legacyV4).getOrThrow()
        assertTrue(parsedV4.incomeRecords.isEmpty())
        assertTrue(parsedV4.customIncomeCategories.isEmpty())
    }

    @Test
    fun `SpriteLedgerContextBuilder and fingerprint reflect multi-source income portfolio`() {
        val records = listOf(
            IncomeRecord(
                id = "inc_1",
                title = "本業薪資",
                amount = 60_000L,
                kind = IncomeKind.FIXED_MONTHLY,
                category = IncomeCategory.SALARY.name,
                receivedDate = "2026-12-01",
                active = true
            ),
            IncomeRecord(
                id = "inc_2",
                title = "設計接案獎金",
                amount = 18_000L,
                kind = IncomeKind.ONE_TIME_BONUS,
                category = "接案設計",
                receivedDate = "2026-12-08"
            )
        )
        val portfolioOff = IncomeEngine.summarize(records, includeBonusInBurdenRatio = false, referenceDate = refDate)
        val portfolioOn = IncomeEngine.summarize(records, includeBonusInBurdenRatio = true, referenceDate = refDate)

        val snapshotOff = SpriteLedgerSnapshot(
            installmentMonthlyDue = 18_000L,
            installmentRemainingDebt = 90_000L,
            installmentActiveCount = 2,
            installmentPaidOffCount = 1,
            installmentOverallProgress = 0.4f,
            installmentNextMonthFreed = 0L,
            installmentEstimatedPayoffMonth = "2027-05",
            activeInstallments = emptyList(),
            mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(emptyList()),
            incomePortfolio = portfolioOff,
            monthlyIncomeBudget = portfolioOff.effectiveMonthlyIncome,
            language = AppLanguage.ZH_TW,
            todayDate = refDate
        )
        val snapshotOn = snapshotOff.copy(
            incomePortfolio = portfolioOn,
            monthlyIncomeBudget = portfolioOn.effectiveMonthlyIncome
        )

        val ctxOff = SpriteLedgerContextBuilder.buildLedgerDigest(snapshotOff)
        assertTrue(ctxOff.contains("Multi-Source Income Portfolio"))
        assertTrue(ctxOff.contains("fixedMonthlyTotal=NT$60,000"))
        assertTrue(ctxOff.contains("currentMonthBonus=NT$18,000"))
        assertTrue(ctxOff.contains("excluded from monthly burden ratio"))
        assertTrue(ctxOff.contains("接案設計"))

        val ctxOn = SpriteLedgerContextBuilder.buildLedgerDigest(snapshotOn)
        assertTrue(ctxOn.contains("effectiveMonthlyIncome=NT$78,000"))
        assertTrue(ctxOn.contains("included in current month burden ratio"))

        val fpOff = DebtInsightTriggerEngine.computeLedgerFingerprint(snapshotOff)
        val fpOn = DebtInsightTriggerEngine.computeLedgerFingerprint(snapshotOn)
        assertNotEquals(fpOff, fpOn)
        assertFalse(fpOff.isBlank())
    }
}
