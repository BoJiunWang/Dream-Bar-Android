package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * 測試層級：JVM Unit Test — [SpriteLedgerContextBuilder] 三層定額摘要、脫敏與修剪優先序驗證。
 */
class DreamSpriteContextBuilderTest {

    private val refDate = LocalDate.of(2026, 12, 15)
    private val refYm = YearMonth.of(2026, 12)

    @Test
    fun `buildScopedDigest includes category breakdown sanitizes notes and excludes counterparty PII`() {
        val input = SpriteRawLedgerInput(
            allInstallments = listOf(
                InstallmentItem(
                    id = "i1",
                    itemName = "筆電 0912345678",
                    bankName = "玉山銀行",
                    totalAmount = 36000L,
                    totalPeriods = 12,
                    remainingPeriods = 6,
                    amountPerPeriod = 3000L,
                    billingDay = 25,
                    purchaseDate = "2026-06-01",
                    category = "3C",
                    notes = "卡號 4123456789012345"
                )
            ),
            allDailyExpenses = listOf(
                DailyExpense(
                    id = "e1",
                    title = "聚餐 0987654321",
                    amount = 1800L,
                    category = "FOOD",
                    paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
                    bankName = "玉山銀行",
                    expenseDate = "2026-12-03",
                    counterpartyName = "SECRET_LANDLORD",
                    counterpartyBank = "SECRET_BANK",
                    invoiceNumber = "AB-12345678"
                )
            ),
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = emptyList(),
            charityDonations = emptyList(),
            incomeRecords = emptyList()
        )
        val scope = SpriteAnalysisScope.defaultCurrentMonth(refYm)
        val analysis = SpriteScopeAggregationEngine.aggregate(input, scope, refDate)
        val bundle = DebtInsightTriggerEngine.analyze(analysis, input, AppLanguage.ZH_TW)
        val digest = SpriteLedgerContextBuilder.buildScopedDigest(analysis, bundle, AppLanguage.ZH_TW)

        assertTrue(digest.length <= SpriteLedgerContextBuilder.MAX_DIGEST_CHARS)
        assertTrue(digest.contains("[Tier 1: Scope KPIs & Accounting Manifest]"))
        assertTrue(digest.contains("[Tier 2: Monthly Matrix"))
        assertTrue(digest.contains("[Per-Category Breakdown]"))
        assertTrue(digest.contains("[Record Alias Allowlist]"))
        assertTrue(digest.contains("[REDACTED]"))
        assertFalse(digest.contains("0912345678"))
        assertFalse(digest.contains("4123456789012345"))
        assertFalse(digest.contains("SECRET_LANDLORD"))
        assertFalse(digest.contains("SECRET_BANK"))
        assertFalse(digest.contains("AB-12345678"))
    }

    @Test
    fun `buildScopedDigest enforces 6500 char cap while protecting Tier 1, Tier 2 and Alias Allowlist`() {
        val manyExpenses = (1..40).map { idx ->
            DailyExpense(
                id = "exp_$idx",
                title = "大額日常項目_${idx}_" + "甲".repeat(30),
                amount = 1000L + idx,
                category = "CAT_${idx % 12}",
                paymentMethod = DailyPaymentMethod.CASH,
                expenseDate = "2026-12-01",
                notes = "備註內容_" + "乙".repeat(35)
            )
        }
        val input = SpriteRawLedgerInput(
            allInstallments = emptyList(),
            allDailyExpenses = manyExpenses,
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = emptyList(),
            charityDonations = emptyList(),
            incomeRecords = emptyList()
        )
        val analysis = SpriteScopeAggregationEngine.aggregate(input, SpriteAnalysisScope.defaultCurrentMonth(refYm), refDate)
        val bundle = DebtInsightTriggerEngine.analyze(analysis, input, AppLanguage.ZH_TW)
        val digest = SpriteLedgerContextBuilder.buildScopedDigest(analysis, bundle, AppLanguage.ZH_TW)

        assertTrue(digest.length <= SpriteLedgerContextBuilder.MAX_DIGEST_CHARS)
        assertTrue(digest.contains("[Tier 1: Scope KPIs & Accounting Manifest]"))
        assertTrue(digest.contains("[Tier 2: Monthly Matrix"))
        assertTrue(digest.contains("[Record Alias Allowlist]"))
    }

    @Test
    fun `buildScopedTemplateInputs omits legacy lens coachMemory and whatIfContext`() {
        val input = SpriteRawLedgerInput(
            allInstallments = emptyList(),
            allDailyExpenses = emptyList(),
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = emptyList(),
            charityDonations = emptyList(),
            incomeRecords = emptyList()
        )
        val analysis = SpriteScopeAggregationEngine.aggregate(input, SpriteAnalysisScope.defaultCurrentMonth(refYm), refDate)
        val bundle = DebtInsightTriggerEngine.analyze(analysis, input, AppLanguage.ZH_TW)
        val inputs = SpriteLedgerContextBuilder.buildScopedTemplateInputs(
            analysis = analysis,
            analysisBundle = bundle,
            runtimeConfig = SpriteRuntimeConfig(AppLanguage.ZH_TW, refDate)
        )
        assertTrue(inputs.containsKey("language"))
        assertTrue(inputs.containsKey("scopeLabel"))
        assertTrue(inputs.containsKey("scopeMode"))
        assertTrue(inputs.containsKey("ledgerDigest"))
        assertFalse(inputs.containsKey("lens"))
        assertFalse(inputs.containsKey("coachMemory"))
        assertFalse(inputs.containsKey("whatIfContext"))
    }

    @Test
    fun `buildPreviousSpeechSummary preserves head and tail of recent threads`() {
        val thread = SpriteAnalysisThread(
            id = "t1",
            dateKey = "2026-12-15",
            languageTag = "zh-TW",
            scope = SpriteAnalysisScope.defaultCurrentMonth(refYm),
            scopeMode = SpriteScopeMode.DEFAULT_CURRENT_MONTH,
            scopeLabel = "2026-12 · ALL",
            scopeManifest = "m",
            voiceStyle = SpriteVoiceStyle.WARM_HUMOR,
            ledgerFingerprint = "fp",
            digestSnapshot = "d",
            aliasLookup = emptyList(),
            rootInsight = StructuredSpriteInsight(
                headline = "HEAD_MARKER",
                body = "中段".repeat(80) + "TAIL_MARKER"
            )
        )
        val summary = SpriteLedgerContextBuilder.buildPreviousSpeechSummary(listOf(thread))
        assertNotNull(summary)
        assertTrue(summary!!.contains("HEAD_MARKER"))
        assertTrue(summary.contains("TAIL_MARKER"))
    }
}
