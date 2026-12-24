package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.ReminderScheduleEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.system.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 檔案層級：Test / 圓夢提醒日期計算與 .ics 多重 VALARM 匯出單元測試
 * 套用模式：Pure Domain Unit Testing（無 Android Context 依賴，驗證月底收斂、跨月、閏年與跨年邊界）
 *
 * 為什麼這樣設計（Why）：
 * 工具箱支援「前 3 天／前 1 天／當天」多選後，跨月（2/26 → 3/1）、閏年（2028/2/27 → 3/1）、
 * 跨年（12/29 → 1/1）與 31 日收斂（2/28）都是最容易出錯的邊界日期；
 * 以純 JVM 測試一次鎖定所有日期規則與 `.ics` 匯出同步行為。
 */
class ReminderScheduleEngineTest {

    @Test
    fun matchLeadDay_matchesSameDayOneDayAndThreeDaysBefore() {
        val all = setOf(
            ReminderLeadDay.THREE_DAYS_BEFORE,
            ReminderLeadDay.ONE_DAY_BEFORE,
            ReminderLeadDay.ON_DUE_DAY
        )

        assertEquals(
            ReminderLeadDay.THREE_DAYS_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 12), 15, all)
        )
        assertNull(
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 13), 15, all)
        )
        assertEquals(
            ReminderLeadDay.ONE_DAY_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 14), 15, all)
        )
        assertEquals(
            ReminderLeadDay.ON_DUE_DAY,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 15), 15, all)
        )
        assertNull(
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 16), 15, all)
        )
    }

    @Test
    fun matchLeadDay_handlesMonthBoundaryLeapYearAndYearRollover() {
        val all = ReminderLeadDay.entries.toSet()

        // 非閏年 2026-02-26 距離 2026-03-01 剛好 3 天
        assertEquals(
            ReminderLeadDay.THREE_DAYS_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 2, 26), 1, all)
        )
        // 閏年 2028-02-26 距離 2028-03-01 為 4 天（不觸發），2028-02-27 才是前 3 天
        assertNull(
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2028, 2, 26), 1, all)
        )
        assertEquals(
            ReminderLeadDay.THREE_DAYS_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2028, 2, 27), 1, all)
        )
        // 跨年：2026-12-29 距離 2027-01-01 剛好 3 天
        assertEquals(
            ReminderLeadDay.THREE_DAYS_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 12, 29), 1, all)
        )
        // 31 日收斂至非閏年 2 月 28 日：2026-02-25 距離 2026-02-28 剛好 3 天
        assertEquals(
            ReminderLeadDay.THREE_DAYS_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 2, 25), 31, all)
        )
    }

    @Test
    fun matchLeadDay_respectsUserSelectedSubsetAndEmptySet() {
        val defaultOnly = ReminderLeadDay.DEFAULT_SET
        // 預設（前 1 天 + 當天）不應在前 3 天觸發
        assertNull(
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 12), 15, defaultOnly)
        )
        assertEquals(
            ReminderLeadDay.ONE_DAY_BEFORE,
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 14), 15, defaultOnly)
        )
        assertNull(
            ReminderScheduleEngine.matchLeadDay(LocalDate.of(2026, 11, 15), 15, emptySet())
        )
    }

    @Test
    fun toIcsCalendar_emitsValarmsMatchingSelectedReminderLeadDays() {
        val item = InstallmentItem(
            id = "inst-ics-1",
            itemName = "筆電",
            bankName = "玉山銀行",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 6,
            amountPerPeriod = 3_000L,
            billingDay = 10,
            purchaseDate = "2026-06-01",
            category = "ELECTRONICS"
        )
        val banks = listOf(
            BankSetting(
                id = "b1",
                bankName = "玉山銀行",
                statementClosingDay = 15,
                paymentDueDay = 28
            )
        )

        val icsAll = ExportImportCodec.toIcsCalendar(
            items = listOf(item),
            bankSettings = banks,
            today = LocalDate.of(2026, 11, 10),
            reminderLeadDays = setOf(
                ReminderLeadDay.THREE_DAYS_BEFORE,
                ReminderLeadDay.ONE_DAY_BEFORE,
                ReminderLeadDay.ON_DUE_DAY
            )
        )
        assertTrue(icsAll.contains("DTSTART:20261128T090000"))
        assertTrue(icsAll.contains("TRIGGER:-P3D"))
        assertTrue(icsAll.contains("TRIGGER:-P1D"))
        assertTrue(icsAll.contains("TRIGGER:PT0S"))

        val icsDefault = ExportImportCodec.toIcsCalendar(
            items = listOf(item),
            bankSettings = banks,
            today = LocalDate.of(2026, 11, 10)
        )
        assertFalse(icsDefault.contains("TRIGGER:-P3D"))
        assertTrue(icsDefault.contains("TRIGGER:-P1D"))
        assertTrue(icsDefault.contains("TRIGGER:PT0S"))
    }

    @Test
    fun computeNextTriggerDelayMs_handlesFuturePastAndClamping() {
        val zone = ZoneId.of("Asia/Taipei")
        val now = ZonedDateTime.of(2026, 12, 24, 10, 0, 0, 0, zone)

        // 同日未來時間：10:00 -> 21:30 = 11 小時 30 分
        val futureDelay = ReminderScheduler.computeNextTriggerDelayMs(now, 21, 30)
        assertEquals(690L * 60_000L, futureDelay)

        // 同日已過時間：10:00 -> 明日 09:00 = 23 小時
        val pastDelay = ReminderScheduler.computeNextTriggerDelayMs(now, 9, 0)
        assertEquals(23L * 60L * 60_000L, pastDelay)

        // 越界值防禦：99:99 -> 23:59
        val clampedDelay = ReminderScheduler.computeNextTriggerDelayMs(now, 99, 99)
        assertEquals((13L * 60L + 59L) * 60_000L, clampedDelay)
    }

    @Test
    fun toIcsCalendar_usesCustomReminderTimeAndWrapsMidnight() {
        val item = InstallmentItem(
            id = "inst-ics-custom",
            itemName = "耳機",
            bankName = "玉山銀行",
            totalAmount = 6_000L,
            totalPeriods = 6,
            remainingPeriods = 3,
            amountPerPeriod = 1_000L,
            billingDay = 28,
            purchaseDate = "2026-10-01",
            category = "ELECTRONICS"
        )
        val banks = listOf(
            BankSetting(
                id = "b1",
                bankName = "玉山銀行",
                statementClosingDay = 15,
                paymentDueDay = 28
            )
        )

        val icsEvening = ExportImportCodec.toIcsCalendar(
            items = listOf(item),
            bankSettings = banks,
            today = LocalDate.of(2026, 11, 10),
            reminderHour = 21,
            reminderMinute = 45
        )
        assertTrue(icsEvening.contains("DTSTART:20261128T214500"))
        assertTrue(icsEvening.contains("DTEND:20261128T221500"))

        val icsMidnight = ExportImportCodec.toIcsCalendar(
            items = listOf(item),
            bankSettings = banks,
            today = LocalDate.of(2026, 11, 10),
            reminderHour = 23,
            reminderMinute = 45
        )
        assertTrue(icsMidnight.contains("DTSTART:20261128T234500"))
        assertTrue(icsMidnight.contains("DTEND:20261129T001500"))
    }
}
