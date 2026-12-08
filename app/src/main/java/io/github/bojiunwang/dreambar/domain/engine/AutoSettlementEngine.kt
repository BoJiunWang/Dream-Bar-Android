package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CelebrationEvent
import io.github.bojiunwang.dreambar.domain.model.CelebrationMode
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 檔案層級：Domain / 分期進度試算與自動到期扣期演算引擎（java.time 現代化版本）
 * 套用模式：Domain Service Pattern（純函式領域服務）
 * 原生 API：`java.time.LocalDate`、`YearMonth`、`ChronoUnit.MONTHS`
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「新增時立即算好初始進度」與「開機自動扣期」統一收斂於同一套銀行繳款日公式，
 *    徹底區分銀行「結帳日 (`statementClosingDay`)」與「繳款日 (`paymentDueDay`)」：
 *    結帳日決定首期帳單落入哪一個月，繳款日決定該期何時正式完成並扣減剩餘期數。
 * 2. 透過 `lastAutoSettledCycle (yyyy-MM)` 記錄最後一次已結算的繳款月份，
 *    對缺乏歷史紀錄的舊資料改以最後更新日與已繳期數推算安全基準，避免修改結帳日後誤從購買日整段倒扣。
 */
data class InitialProgressSnapshot(
    val paidPeriods: Int,
    val remainingPeriods: Int,
    val lastAutoSettledCycle: String,
    val effectiveDueDay: Int
)

data class AutoSettlementResult(
    val updatedItems: List<InstallmentItem>,
    val celebrationEvents: List<CelebrationEvent>
)

object AutoSettlementEngine {

    private val CYCLE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    /**
     * 依銀行名稱（忽略大小寫與前後空白）查找對應的銀行帳單設定。
     */
    fun findBankSetting(bankName: String, bankSettings: List<BankSetting>): BankSetting? {
        val key = bankName.trim()
        if (key.isEmpty()) return null
        return bankSettings.firstOrNull { it.bankName.trim().equals(key, ignoreCase = true) }
    }

    /**
     * 取得分期項目的有效繳款完成日（優先跟隨銀行設定之繳款日，未設時退回分期本身欄位）。
     */
    fun effectiveDueDay(itemBillingDay: Int, bankSetting: BankSetting?): Int =
        (bankSetting?.paymentDueDay ?: itemBillingDay).coerceIn(1, 31)

    /**
     * 計算指定月份實際落下的繳款日期（自動收斂月底如 2/28、4/30）。
     */
    fun dueDateInMonth(yearMonth: YearMonth, dueDay: Int): LocalDate =
        yearMonth.atDay(dueDay.coerceIn(1, yearMonth.lengthOfMonth()))

    /**
     * 推算截至 [today]（含當天）為止，最近一個已經過期的繳款月份。
     */
    fun latestElapsedDueYearMonth(today: LocalDate, dueDay: Int): YearMonth {
        val currentYm = YearMonth.from(today)
        val currentDueDate = dueDateInMonth(currentYm, dueDay)
        return if (!today.isBefore(currentDueDate)) currentYm else currentYm.minusMonths(1)
    }

    /**
     * 依消費日與銀行結帳／繳款週期推算「第 1 期」應繳款月份：
     * - 有設定銀行時：若消費日 <= 結帳日則入當月帳單，否則入次月帳單；
     *   若銀行繳款日 < 結帳日（代表跨月繳款，如 20 日結帳、次月 5 日繳款），繳款月份再往後推 1 個月。
     * - 未設定銀行時：無結帳日可判斷，保守以消費日次月起算第 1 期。
     */
    fun firstDueYearMonth(purchaseDate: LocalDate, bankSetting: BankSetting?): YearMonth {
        val purchaseYm = YearMonth.from(purchaseDate)
        if (bankSetting == null) {
            return purchaseYm.plusMonths(1)
        }
        val closingDay = bankSetting.statementClosingDay.coerceIn(1, purchaseYm.lengthOfMonth())
        val firstClosingYm = if (purchaseDate.dayOfMonth <= closingDay) {
            purchaseYm
        } else {
            purchaseYm.plusMonths(1)
        }
        return if (bankSetting.paymentDueDay < bankSetting.statementClosingDay) {
            firstClosingYm.plusMonths(1)
        } else {
            firstClosingYm
        }
    }

    /**
     * 於新增分期或即時預覽時，依入手日期、銀行結帳／繳款日與總期數直接計算正確的已完成期數與初始結算週期。
     */
    fun calculateInitialProgress(
        purchaseDateStr: String,
        totalPeriods: Int,
        bankSetting: BankSetting?,
        fallbackBillingDay: Int = 15,
        today: LocalDate = LocalDate.now()
    ): InitialProgressSnapshot {
        val safeTotal = totalPeriods.coerceIn(1, 360)
        val dueDay = effectiveDueDay(fallbackBillingDay, bankSetting)
        val purchaseDate = parseLocalDateOrNull(purchaseDateStr) ?: today
        val firstDueYm = firstDueYearMonth(purchaseDate, bankSetting)
        val latestElapsedYm = latestElapsedDueYearMonth(today, dueDay)

        val elapsedPeriods = if (latestElapsedYm.isBefore(firstDueYm)) {
            0
        } else {
            (ChronoUnit.MONTHS.between(firstDueYm, latestElapsedYm).toInt() + 1).coerceIn(0, safeTotal)
        }
        val remaining = (safeTotal - elapsedPeriods).coerceIn(0, safeTotal)
        // 若尚無任何一期到期，基準週期停在首期前一個月，確保首期繳款日一到即可推進第 1 期
        val baselineYm = if (elapsedPeriods == 0) {
            firstDueYm.minusMonths(1)
        } else {
            latestElapsedYm
        }
        return InitialProgressSnapshot(
            paidPeriods = elapsedPeriods,
            remainingPeriods = remaining,
            lastAutoSettledCycle = baselineYm.format(CYCLE_FMT),
            effectiveDueDay = dueDay
        )
    }

    /**
     * 為既有資料產生安全的結算週期基準字串（用於編輯或手動微調時補齊 `lastAutoSettledCycle`）。
     */
    fun safeCycleBaseline(
        item: InstallmentItem,
        bankSetting: BankSetting?,
        today: LocalDate = LocalDate.now()
    ): String {
        val existing = item.lastAutoSettledCycle?.takeIf {
            runCatching { YearMonth.parse(it, CYCLE_FMT) }.isSuccess
        }
        if (existing != null) return existing
        val dueDay = effectiveDueDay(item.billingDay, bankSetting)
        val purchaseDate = parseLocalDateOrNull(item.purchaseDate) ?: today
        val firstDueYm = firstDueYearMonth(purchaseDate, bankSetting)
        val latestElapsedYm = latestElapsedDueYearMonth(today, dueDay)
        val paidFloorYm = if (item.paidPeriods > 0) {
            firstDueYm.plusMonths((item.paidPeriods - 1).toLong())
        } else {
            firstDueYm.minusMonths(1)
        }
        return maxOf(latestElapsedYm, paidFloorYm).format(CYCLE_FMT)
    }

    /**
     * 掃描所有未繳清分期，判斷是否已越過銀行繳款完成日並計算新剩餘期數。
     */
    fun evaluate(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AutoSettlementResult {
        val bankMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim().lowercase() }
        val updated = mutableListOf<InstallmentItem>()
        val celebrations = mutableListOf<CelebrationEvent>()

        for (item in items) {
            if (item.isPaidOff) continue

            val bankSetting = bankMap[item.bankName.trim().lowercase()]
            val dueDay = effectiveDueDay(item.billingDay, bankSetting)
            val targetYm = latestElapsedDueYearMonth(today, dueDay)
            val targetCycle = targetYm.format(CYCLE_FMT)

            val parsedSavedCycle = item.lastAutoSettledCycle?.let {
                runCatching { YearMonth.parse(it, CYCLE_FMT) }.getOrNull()
            }

            val baselineYm = if (parsedSavedCycle != null) {
                parsedSavedCycle
            } else {
                // 舊資料若尚無 lastAutoSettledCycle，以「最後更新日當時已過週期」與「已繳期數推算週期」取最大值為基準，
                // 避免更改銀行結帳／繳款日後把購買日以來的歷史月數重複從剩餘期數扣除。
                val purchaseDate = parseLocalDateOrNull(item.purchaseDate) ?: today
                val firstDueYm = firstDueYearMonth(purchaseDate, bankSetting)
                val updatedDate = if (item.updatedAt > 0L) {
                    Instant.ofEpochMilli(item.updatedAt).atZone(zoneId).toLocalDate()
                } else {
                    today
                }
                val elapsedAtUpdated = latestElapsedDueYearMonth(updatedDate, dueDay)
                val paidFloorYm = if (item.paidPeriods > 0) {
                    firstDueYm.plusMonths((item.paidPeriods - 1).toLong())
                } else {
                    firstDueYm.minusMonths(1)
                }
                maxOf(firstDueYm.minusMonths(1), elapsedAtUpdated, paidFloorYm)
            }

            if (!targetYm.isAfter(baselineYm)) {
                continue
            }

            val monthsDiff = ChronoUnit.MONTHS.between(baselineYm, targetYm).toInt()
            if (monthsDiff <= 0) {
                continue
            }

            val deducted = monthsDiff.coerceAtMost(item.remainingPeriods)
            val newRemaining = (item.remainingPeriods - deducted).coerceAtLeast(0)
            val updatedItem = item.copy(
                remainingPeriods = newRemaining,
                billingDay = dueDay,
                lastAutoSettledCycle = targetCycle,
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

    private fun parseLocalDateOrNull(raw: String): LocalDate? {
        val trimmed = raw.trim().take(10)
        if (trimmed.length < 10) return null
        return runCatching { LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
    }
}
