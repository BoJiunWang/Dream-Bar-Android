package io.github.bojiunwang.dreamprogress.domain.engine

import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationEvent
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationMode
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import java.util.Calendar
import java.util.Locale

/**
 * 檔案層級：Domain / 自動到期扣期演算引擎
 * 套用模式：Domain Service Pattern
 *
 * 為什麼這樣設計（Why）：
 * 當使用者隔月開啟 App 且已越過銀行結帳日（或分期帳單日）時，自動計算應推進之期數，
 * 透過 lastAutoSettledCycle (YYYY-MM) 確保同一帳期絕不重複扣期，並產出對應的慶祝事件。
 */
data class AutoSettlementResult(
    val updatedItems: List<InstallmentItem>,
    val celebrationEvents: List<CelebrationEvent>
)

object AutoSettlementEngine {

    /**
     * 掃描所有未繳清分期，判斷是否已越過當月結帳日／帳單日並計算新剩餘期數。
     */
    fun evaluate(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        today: Calendar = Calendar.getInstance()
    ): AutoSettlementResult {
        val currentYear = today.get(Calendar.YEAR)
        val currentMonth = today.get(Calendar.MONTH) + 1
        val currentDay = today.get(Calendar.DAY_OF_MONTH)
        val currentCycle = String.format(Locale.US, "%04d-%02d", currentYear, currentMonth)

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

            // 若無歷史自動扣期紀錄，且建立或購買日期即為本月，避免當月剛新增就立刻自動扣一期
            val purchaseCycle = item.purchaseDate.take(7)
            val baselineCycle = item.lastAutoSettledCycle ?: purchaseCycle
            val monthsDiff = computeMonthDiff(baselineCycle, currentCycle)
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
                    totalAmount = updatedItem.totalAmount
                )
            )
        }

        return AutoSettlementResult(
            updatedItems = updated,
            celebrationEvents = celebrations
        )
    }

    private fun computeMonthDiff(fromCycle: String, toCycle: String): Int {
        val fromParts = fromCycle.split("-")
        val toParts = toCycle.split("-")
        if (fromParts.size < 2 || toParts.size < 2) return 0
        val fy = fromParts[0].toIntOrNull() ?: return 0
        val fm = fromParts[1].toIntOrNull() ?: return 0
        val ty = toParts[0].toIntOrNull() ?: return 0
        val tm = toParts[1].toIntOrNull() ?: return 0
        return (ty - fy) * 12 + (tm - fm)
    }
}
