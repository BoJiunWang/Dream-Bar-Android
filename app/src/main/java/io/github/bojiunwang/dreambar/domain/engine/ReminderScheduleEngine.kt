package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * 檔案層級：Domain / 圓夢繳款提醒日期計算引擎（純 Kotlin，無 Android 依賴）
 * 套用模式：Pure Domain Service / Strategy Pattern（集中封裝提醒時機匹配規則）
 * 原生 API：java.time.LocalDate、java.time.YearMonth、java.time.temporal.ChronoUnit
 *
 * 為什麼這樣設計（Why）：
 * 若把「今天是否為繳款日前 3 天／前 1 天／當天」寫死在 `PaymentReminderWorker` 內並只比對 `dayOfMonth`，
 * 遇到大小月（31 日收斂到 2/28、4/30）、跨月（2/26 提醒 3/1）或跨年（12/29 提醒 1/1）就會算錯，
 * 且因為綁定 WorkManager 與 Context 而難以單元測試。
 * 抽成純領域引擎後，`PaymentReminderWorker` 與 `ExportImportCodec.toIcsCalendar` 共用同一套日期推算，
 * 也能直接用 JVM 單元測試精準驗證所有邊界日期。
 */
object ReminderScheduleEngine {

    /**
     * 計算指定月份實際落下的有效繳款日（自動將 29–31 日收斂至當月最後一天，例如 2/28 或 4/30）。
     */
    fun effectiveDueDate(yearMonth: YearMonth, configuredDueDay: Int): LocalDate {
        val safeDay = configuredDueDay.coerceIn(1, 31).coerceAtMost(yearMonth.lengthOfMonth())
        return yearMonth.atDay(safeDay)
    }

    /**
     * 推算自 [today]（含當天）起的下一個有效繳款日期。
     *
     * 若本月的繳款日尚未過去（含今天），回傳本月繳款日；否則推進至次月並重新做月底收斂。
     */
    fun nextDueDate(today: LocalDate, configuredDueDay: Int): LocalDate {
        val thisMonth = YearMonth.from(today)
        val thisMonthDue = effectiveDueDate(thisMonth, configuredDueDay)
        return if (!thisMonthDue.isBefore(today)) {
            thisMonthDue
        } else {
            effectiveDueDate(thisMonth.plusMonths(1), configuredDueDay)
        }
    }

    /**
     * 判斷 [today] 是否命中使用者已啟用的任一提醒時機（[enabledLeadDays]）。
     *
     * 透過計算 [today] 與 [nextDueDate] 的實際日曆天數差，天然正確處理月底、閏年與跨年邊界。
     * 若未命中或 [enabledLeadDays] 為空，回傳 `null`。
     */
    fun matchLeadDay(
        today: LocalDate,
        configuredDueDay: Int,
        enabledLeadDays: Set<ReminderLeadDay>
    ): ReminderLeadDay? {
        if (enabledLeadDays.isEmpty()) return null
        val targetDueDate = nextDueDate(today, configuredDueDay)
        val daysUntilDue = ChronoUnit.DAYS.between(today, targetDueDate).toInt()
        return enabledLeadDays.firstOrNull { it.daysBefore == daysUntilDue }
    }
}
