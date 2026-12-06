package io.github.bojiunwang.dreamprogress.domain.engine

import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationEvent
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationMode
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 檔案層級：Domain / 自動到期扣期演算引擎（java.time 現代化版本）
 * 套用模式：Domain Service Pattern
 *
 * 為什麼這樣設計（Why）：
 * 採用 `java.time.LocalDate`、`YearMonth` 與 `ChronoUnit.MONTHS` 取代舊式 `Calendar` 與字串切分，
 * 透過 `lastAutoSettledCycle (YYYY-MM)` 確保同一帳期絕不重複扣期，並產出對應的慶祝事件。
 */
data class AutoSettlementResult(
    val updatedItems: List<InstallmentItem>,
    val celebrationEvents: List<CelebrationEvent>
)

object AutoSettlementEngine {

    private val CYCLE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    /**
     * 掃描所有未繳清分期，判斷是否已越過當月結帳日／帳單日並計算新剩餘期數。
     */
    fun evaluate(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        today: LocalDate = LocalDate.now()
    ): AutoSettlementResult {
        val currentYm = YearMonth.from(today)
        val currentCycle = currentYm.format(CYCLE_FMT)
        val currentDay = today.dayOfMonth

        val bankMap = bankSettings.associateBy { it.bankName.trim() }
        val updated = mutableListOf<InstallmentItem>()
        val celebrations = mutableListOf<CelebrationEvent>()

        for (item in items) {
            if (item.isPaidOff) continue

            // 若已有本週期自動扣期紀錄，跳過不重複扣減
            if (item.lastAutoSettledCycle != null && item.lastAutoSettledCycle >= currentCycle) {
                continue
            }

            // 優先採用該銀行設定之結帳日，否則採用分期本身之帳單日
            val closingDay = bankMap[item.bankName.trim()]?.statementClosingDay ?: item.billingDay
            if (currentDay < closingDay) {
                continue
            }

            // 若無歷史自動扣期紀錄，且購買日期即為本月，避免當月剛新增就立刻自動扣一期
            val baselineCycle = item.lastAutoSettledCycle ?: item.purchaseDate.take(7)
            val baselineYm = runCatching { YearMonth.parse(baselineCycle, CYCLE_FMT) }.getOrNull() ?: continue
            val monthsDiff = ChronoUnit.MONTHS.between(baselineYm, currentYm).toInt()
            if (monthsDiff <= 0) {
                continue
            }

            val deducted = monthsDiff.coerceAtMost(item.remainingPeriods)
            val newRemaining = (item.remainingPeriods - deducted).coerceAtLeast(0)
            val updatedItem = item.copy(
                remainingPeriods = newRemaining,
                lastAutoSettledCycle = currentCycle,
                updatedAt = System.currentTimeMillis()
            )
            updated.add(updatedItem)

            val mode = if (newRemaining == 0) {
                CelebrationMode.PAID_OFF
            } else {
                CelebrationMode.SINGLE_PERIOD
            }
            celebrations.add(
                CelebrationEvent(
                    mode = mode,
                    itemName = updatedItem.itemName,
                    bankName = updatedItem.bankName,
                    totalPeriods = updatedItem.totalPeriods,
                    paidPeriods = updatedItem.paidPeriods,
                    amountPerPeriod = updatedItem.amountPerPeriod,
                    totalAmount = updatedItem.totalPayableAmount
                )
            )
        }

        return AutoSettlementResult(
            updatedItems = updated,
            celebrationEvents = celebrations
        )
    }
}
