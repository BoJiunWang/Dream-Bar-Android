package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.core.clearRateLimitCooldown
import io.github.bojiunwang.dreambar.core.isAppCheckRateLimitError
import io.github.bojiunwang.dreambar.core.recordRateLimitCooldown
import io.github.bojiunwang.dreambar.core.remainingRateLimitCooldownSeconds
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * 檔案層級：Test / 分期進度自動試算、銀行繳款日扣期引擎與 App Check 限流冷卻防護單元測試
 * 套用模式：Deterministic Clock Testing（注入固定 LocalDate 驗證邊界條件）
 *
 * 為什麼這樣設計（Why）：
 * 驗證：
 * 1. 新增分期時即依銀行結帳／繳款週期即時計算已完成期數，且隔次啟動不重複扣期。
 * 2. 自動扣期引擎一律以「繳款日 (`paymentDueDay`)」作為完成日，而非結帳日。
 * 3. 修改舊資料的結帳／繳款日後重新評估，絕不會將購買日至今的歷史月數從現有剩餘期數整段倒扣。
 * 4. reCAPTCHA / App Check 觸發 `Too many attempts.` 時會正確識別限流並啟動冷卻計時。
 */
class AutoSettlementEngineTest {

    @After
    fun tearDown() {
        clearRateLimitCooldown()
    }

    private fun bank(
        name: String = "玉山銀行",
        closingDay: Int = 15,
        dueDay: Int = 28
    ) = BankSetting(
        id = "bank-1",
        bankName = name,
        statementClosingDay = closingDay,
        paymentDueDay = dueDay
    )

    @Test
    fun calculateInitialProgress_sameMonthBeforeDueDay_staysZeroUntilDueDayThenAdvances() {
        val setting = bank(closingDay = 15, dueDay = 28)
        val initial = AutoSettlementEngine.calculateInitialProgress(
            purchaseDateStr = "2026-12-08",
            totalPeriods = 12,
            bankSetting = setting,
            today = LocalDate.of(2026, 12, 8)
        )

        assertEquals(0, initial.paidPeriods)
        assertEquals(12, initial.remainingPeriods)
        assertEquals("2026-11", initial.lastAutoSettledCycle)
        assertEquals(28, initial.effectiveDueDay)

        val item = InstallmentItem(
            id = "inst-new",
            itemName = "筆電",
            bankName = "玉山銀行",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = initial.remainingPeriods,
            amountPerPeriod = 3_000L,
            billingDay = initial.effectiveDueDay,
            purchaseDate = "2026-12-08",
            category = "ELECTRONICS",
            lastAutoSettledCycle = initial.lastAutoSettledCycle
        )

        // 介於結帳日 (15) 與繳款日 (28) 之間：尚未到繳款日，不應扣期
        val onClosingDay = AutoSettlementEngine.evaluate(
            items = listOf(item),
            bankSettings = listOf(setting),
            today = LocalDate.of(2026, 12, 20)
        )
        assertTrue(onClosingDay.updatedItems.isEmpty())

        // 到了繳款日 (28) 才正式完成第 1 期
        val onDueDay = AutoSettlementEngine.evaluate(
            items = listOf(item),
            bankSettings = listOf(setting),
            today = LocalDate.of(2026, 12, 28)
        )
        assertEquals(1, onDueDay.updatedItems.size)
        assertEquals(11, onDueDay.updatedItems.first().remainingPeriods)
        assertEquals("2026-12", onDueDay.updatedItems.first().lastAutoSettledCycle)
    }

    @Test
    fun calculateInitialProgress_pastPurchase_calculatesPaidPeriodsAtCreationAndSkipsRedundantEval() {
        val setting = bank(closingDay = 15, dueDay = 28)
        // 10/10 消費 <= 10/15 結帳：第 1 期 10/28、第 2 期 11/28 已於 12/08 前繳完
        val initial = AutoSettlementEngine.calculateInitialProgress(
            purchaseDateStr = "2026-10-10",
            totalPeriods = 12,
            bankSetting = setting,
            today = LocalDate.of(2026, 12, 8)
        )

        assertEquals(2, initial.paidPeriods)
        assertEquals(10, initial.remainingPeriods)
        assertEquals("2026-11", initial.lastAutoSettledCycle)

        val item = InstallmentItem(
            id = "inst-past",
            itemName = "手機",
            bankName = "玉山銀行",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = initial.remainingPeriods,
            amountPerPeriod = 3_000L,
            billingDay = initial.effectiveDueDay,
            purchaseDate = "2026-10-10",
            category = "ELECTRONICS",
            lastAutoSettledCycle = initial.lastAutoSettledCycle
        )

        // 下次重開 App（同日或繳款日前）絕不會重複扣成已完成 3 期
        val reEval = AutoSettlementEngine.evaluate(
            items = listOf(item),
            bankSettings = listOf(setting),
            today = LocalDate.of(2026, 12, 9)
        )
        assertTrue(reEval.updatedItems.isEmpty())
    }

    @Test
    fun calculateInitialProgress_crossMonthDueDay_shiftsFirstDueToFollowingMonth() {
        // 20 日結帳、次月 5 日繳款；11/10 消費 -> 11/20 結帳 -> 12/05 才繳第 1 期
        val setting = bank(closingDay = 20, dueDay = 5)
        val beforeFirstDue = AutoSettlementEngine.calculateInitialProgress(
            purchaseDateStr = "2026-11-10",
            totalPeriods = 6,
            bankSetting = setting,
            today = LocalDate.of(2026, 12, 4)
        )
        assertEquals(0, beforeFirstDue.paidPeriods)
        assertEquals(6, beforeFirstDue.remainingPeriods)

        val onFirstDue = AutoSettlementEngine.calculateInitialProgress(
            purchaseDateStr = "2026-11-10",
            totalPeriods = 6,
            bankSetting = setting,
            today = LocalDate.of(2026, 12, 5)
        )
        assertEquals(1, onFirstDue.paidPeriods)
        assertEquals(5, onFirstDue.remainingPeriods)
    }

    @Test
    fun evaluate_legacyItemAfterChangingClosingOrDueDay_doesNotWipeOutRemainingPeriods() {
        val updatedBank = bank(closingDay = 3, dueDay = 5)
        val zone = ZoneId.of("Asia/Taipei")
        val updatedAtMillis = LocalDate.of(2026, 12, 1)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

        // 舊資料無 lastAutoSettledCycle，6 個月前購買、12 期已剩 6 期；使用者更改銀行結帳／繳款日後不應被倒扣成 0 期
        val legacyItem = InstallmentItem(
            id = "inst-legacy",
            itemName = "冷氣",
            bankName = "玉山銀行",
            totalAmount = 60_000L,
            totalPeriods = 12,
            remainingPeriods = 6,
            amountPerPeriod = 5_000L,
            billingDay = 25,
            purchaseDate = "2026-06-01",
            category = "APPLIANCES",
            lastAutoSettledCycle = null,
            updatedAt = updatedAtMillis
        )

        // 若更新日為 12/01（尚未過 12/05 繳款日），重開時最多僅推進 12/05 這 1 期（6 -> 5），絕不誤扣成已完成 (0 期)
        val resultFromDec1 = AutoSettlementEngine.evaluate(
            items = listOf(legacyItem),
            bankSettings = listOf(updatedBank),
            today = LocalDate.of(2026, 12, 8),
            zoneId = zone
        )
        assertEquals(1, resultFromDec1.updatedItems.size)
        assertEquals(5, resultFromDec1.updatedItems.first().remainingPeriods)

        // 若更新日為 12/07（已過 12/05 繳款日），代表 12 月狀態已反映於現有期數，應完全不扣期
        val sameCycleMillis = LocalDate.of(2026, 12, 7)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
        val resultFromDec7 = AutoSettlementEngine.evaluate(
            items = listOf(legacyItem.copy(updatedAt = sameCycleMillis)),
            bankSettings = listOf(updatedBank),
            today = LocalDate.of(2026, 12, 8),
            zoneId = zone
        )
        assertTrue(resultFromDec7.updatedItems.isEmpty())
    }

    @Test
    fun appCheckRateLimit_detectsTooManyAttemptsAndTracksCooldown() {
        val nested = IllegalStateException(
            "wrapper",
            RuntimeException("Too many attempts.")
        )
        assertTrue(isAppCheckRateLimitError(nested))
        assertFalse(isAppCheckRateLimitError(IllegalStateException("Network timeout")))

        val now = 1_000_000L
        recordRateLimitCooldown(nowMs = now, cooldownMs = 60_000L)
        assertEquals(60L, remainingRateLimitCooldownSeconds(nowMs = now))
        assertEquals(30L, remainingRateLimitCooldownSeconds(nowMs = now + 30_000L))
        assertEquals(0L, remainingRateLimitCooldownSeconds(nowMs = now + 60_000L))
    }
}
