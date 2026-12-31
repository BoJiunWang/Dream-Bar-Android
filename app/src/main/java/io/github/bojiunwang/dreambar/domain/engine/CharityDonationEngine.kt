package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityAmountChange
import io.github.bojiunwang.dreambar.domain.model.CharityAnnualTaxSummary
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationComputedItem
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationOccurrence
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityOrgAnnualBreakdown
import io.github.bojiunwang.dreambar.domain.model.CharityPauseInterval
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.CharitySortOption
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 愛心公益確定性核算與排程引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Pure Domain Service + Strategy Pattern（週期推算、金額歷程、暫停排除與報稅彙整）
 * 原生 API：java.time.LocalDate、java.time.YearMonth、java.time.temporal.ChronoUnit
 *
 * 為什麼這樣設計（Why）：
 * 常態捐款常橫跨數年、涵蓋月／季／年不同週期，且中途可能暫停重啟或調整定額金額。
 * 若直接把每期展開寫成數百筆資料庫列，容易因離線重開或跨裝置同步重複入帳；
 * 改由本確定性純領域引擎依據「起捐日 + 週期 + 金額歷程 + 暫停區間」即時推算，
 * 可 100% 確保歷史累積總額、各年度可抵稅彙整、連續行善月數、本月扣款與提醒日期一致無誤，
 * 並能以快速 JVM 單元測試全面覆蓋大小月、閏年 2/29、跨年與調額邊界條件。
 */
object CharityDonationEngine {

    const val MAX_AMOUNT = 100_000_000L
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    fun parseLocalDate(raw: String?): LocalDate? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 10) return null
        return runCatching { LocalDate.parse(trimmed.take(10), DATE_FMT) }.getOrNull()
    }

    fun parseYearMonth(raw: String?): YearMonth? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 7) return null
        return runCatching { YearMonth.parse(trimmed.take(7), YM_FMT) }.getOrNull()
    }

    fun formatDate(date: LocalDate): String = date.format(DATE_FMT)
    fun formatYearMonth(ym: YearMonth): String = ym.format(YM_FMT)

    /**
     * 計算指定年月中實際落下的扣款日（自動將 29–31 日收斂至當月最後一天，例如 2/28、2/29 或 4/30）。
     */
    fun effectiveDeductionDate(yearMonth: YearMonth, deductionDay: Int): LocalDate =
        ReminderScheduleEngine.effectiveDueDate(yearMonth, deductionDay)

    /**
     * 依銀行信用卡設定解析該筆愛心捐款的「實際有效扣款日」：
     * - 僅當付款方式為「信用卡扣款（[CharityPaymentMethod.CREDIT_CARD]）」且指定銀行已於 `bankSettings` 設定帳單繳款日時，
     *   扣款日自動跟隨該銀行的 `paymentDueDay`（與信用卡分期帳單一致）。
     * - 若為銀行轉帳／其他方式，或該銀行尚未設定信用卡繳款日，則保留原本的 `fallbackDeductionDay`。
     */
    fun resolveBankLinkedDeductionDay(
        paymentMethod: CharityPaymentMethod,
        bankName: String,
        fallbackDeductionDay: Int,
        bankSettings: List<BankSetting>
    ): Int {
        val safeFallback = fallbackDeductionDay.coerceIn(1, 31)
        if (paymentMethod != CharityPaymentMethod.CREDIT_CARD || bankName.isBlank() || bankSettings.isEmpty()) {
            return safeFallback
        }
        val matchedBank = AutoSettlementEngine.findBankSetting(bankName, bankSettings)
        return matchedBank?.paymentDueDay?.coerceIn(1, 31) ?: safeFallback
    }

    /**
     * 若該筆常態捐款採信用卡扣款且匹配已設定銀行，回傳已同步為銀行信用卡扣款日的 [CharityDonation] 副本；
     * 供彙總引擎、提醒排程、ICS 行事曆與桌面小工具共用單一真相源，避免銀行改期後出現資料落差。
     */
    fun applyBankCreditCardDueDay(
        donation: CharityDonation,
        bankSettings: List<BankSetting>
    ): CharityDonation {
        if (!donation.isRecurring || bankSettings.isEmpty()) return donation
        val effectiveDay = resolveBankLinkedDeductionDay(
            paymentMethod = donation.paymentMethod,
            bankName = donation.bankName,
            fallbackDeductionDay = donation.deductionDay,
            bankSettings = bankSettings
        )
        return if (effectiveDay == donation.deductionDay) donation else donation.copy(deductionDay = effectiveDay)
    }

    /**
     * 取得自訂月份週期的實際生效月份集合（若清單意外為空，優雅降級為起捐月份避免無扣款或異常）。
     */
    fun effectiveCustomMonths(donation: CharityDonation, fallbackMonth: Int): List<Int> =
        donation.normalizedCustomMonths.ifEmpty { listOf(fallbackMonth.coerceIn(1, 12)) }

    /**
     * 格式化自訂扣款月份摘要（例：繁中「1、8、12 月」、英文「Jan, Aug, Dec」）。
     */
    fun formatCustomMonthsSummary(months: List<Int>, isEnglish: Boolean): String {
        val sorted = months.filter { it in 1..12 }.distinct().sorted()
        if (sorted.isEmpty()) return ""
        return if (isEnglish) {
            sorted.joinToString(", ") { monthNum ->
                Month.of(monthNum).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            }
        } else {
            "${sorted.joinToString("、")} 月"
        }
    }

    /**
     * 判斷 [targetMonth] 是否為該筆常態捐款的扣款月份（對齊起始月份與月／季／年週期）。
     */
    fun isScheduledMonth(
        startMonth: YearMonth,
        targetMonth: YearMonth,
        frequency: CharityDonationFrequency
    ): Boolean {
        if (targetMonth.isBefore(startMonth)) return false
        val step = frequency.intervalMonths
        if (step <= 0) return false
        val monthsDiff = ChronoUnit.MONTHS.between(startMonth, targetMonth)
        return monthsDiff >= 0L && monthsDiff % step.toLong() == 0L
    }

    /**
     * 判斷該常態捐款於指定日期 [date] 是否處於暫停狀態（涵蓋歷史暫停區間與目前尚未重啟之暫停）。
     */
    fun isPausedOn(donation: CharityDonation, date: LocalDate): Boolean {
        if (!donation.isRecurring) return false
        donation.pauseIntervals.forEach { interval ->
            val from = parseLocalDate(interval.pausedFrom) ?: return@forEach
            val resumed = parseLocalDate(interval.resumedAt) ?: return@forEach
            // 區間語意為 [pausedFrom, resumedAt)：復捐當日即恢復有效扣款
            if (!date.isBefore(from) && date.isBefore(resumed)) {
                return true
            }
        }
        if (donation.status == CharityDonationStatus.PAUSED) {
            val since = parseLocalDate(donation.pausedSince)
            if (since == null || !date.isBefore(since)) {
                return true
            }
        }
        return false
    }

    /**
     * 依金額異動歷程解析指定 [yearMonth] 應套用之定額金額（確保調額不回溯修改歷史累積）。
     */
    fun amountForMonth(donation: CharityDonation, yearMonth: YearMonth): Long {
        if (!donation.isRecurring || donation.amountHistory.isEmpty()) {
            return donation.amount.coerceAtLeast(1L)
        }
        val parsed = donation.amountHistory
            .mapNotNull { entry ->
                val ym = parseYearMonth(entry.effectiveYearMonth) ?: return@mapNotNull null
                ym to entry.amount.coerceAtLeast(1L)
            }
            .sortedBy { it.first }
        if (parsed.isEmpty()) return donation.amount.coerceAtLeast(1L)
        val matched = parsed.lastOrNull { !it.first.isAfter(yearMonth) }
        return (matched ?: parsed.first()).second
    }

    /**
     * 展開單筆捐款截至 [throughDate] 為止所有實際已發生之扣款紀錄。
     */
    fun generateRealizedOccurrences(
        donation: CharityDonation,
        throughDate: LocalDate = LocalDate.now()
    ): List<CharityDonationOccurrence> {
        val start = parseLocalDate(donation.startDate) ?: return emptyList()
        if (start.isAfter(throughDate)) return emptyList()

        if (!donation.isRecurring) {
            return listOf(
                CharityDonationOccurrence(
                    donationId = donation.id,
                    organizationName = donation.organizationName,
                    date = start,
                    amount = donation.amount.coerceAtLeast(1L),
                    kind = CharityDonationKind.ONE_TIME,
                    bankName = donation.bankName.trim(),
                    paymentMethod = donation.paymentMethod
                )
            )
        }

        val startMonth = YearMonth.from(start)
        val endMonth = YearMonth.from(throughDate)
        val results = mutableListOf<CharityDonationOccurrence>()

        if (donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
            val targetMonths = effectiveCustomMonths(donation, start.monthValue).toHashSet()
            var cursorMonth = startMonth
            while (!cursorMonth.isAfter(endMonth)) {
                if (cursorMonth.monthValue in targetMonths) {
                    val deductionDate = effectiveDeductionDate(cursorMonth, donation.deductionDay)
                    if (!deductionDate.isBefore(start) &&
                        !deductionDate.isAfter(throughDate) &&
                        !isPausedOn(donation, deductionDate)
                    ) {
                        results += CharityDonationOccurrence(
                            donationId = donation.id,
                            organizationName = donation.organizationName,
                            date = deductionDate,
                            amount = amountForMonth(donation, cursorMonth),
                            kind = CharityDonationKind.RECURRING,
                            bankName = donation.bankName.trim(),
                            paymentMethod = donation.paymentMethod
                        )
                    }
                }
                cursorMonth = cursorMonth.plusMonths(1L)
            }
            return results
        }

        val step = donation.frequency.intervalMonths.coerceAtLeast(1)

        // 若起捐日當月之扣款日早於起捐日，首期自然落在下一個有效週期月（月繳即次月）
        val firstMonthDeduction = effectiveDeductionDate(startMonth, donation.deductionDay)
        var cursorMonth = if (firstMonthDeduction.isBefore(start)) {
            startMonth.plusMonths(1L)
        } else {
            startMonth
        }

        while (!cursorMonth.isAfter(endMonth)) {
            val deductionDate = effectiveDeductionDate(cursorMonth, donation.deductionDay)
            if (!deductionDate.isBefore(start) &&
                !deductionDate.isAfter(throughDate) &&
                !isPausedOn(donation, deductionDate)
            ) {
                results += CharityDonationOccurrence(
                    donationId = donation.id,
                    organizationName = donation.organizationName,
                    date = deductionDate,
                    amount = amountForMonth(donation, cursorMonth),
                    kind = CharityDonationKind.RECURRING,
                    bankName = donation.bankName.trim(),
                    paymentMethod = donation.paymentMethod
                )
            }
            cursorMonth = cursorMonth.plusMonths(step.toLong())
        }
        return results
    }

    /**
     * 推算進行中常態捐款自 [today]（含當天）起的下一次有效扣款日；暫停或單筆回傳 null。
     */
    fun nextDeductionDate(
        donation: CharityDonation,
        today: LocalDate = LocalDate.now()
    ): LocalDate? {
        if (!donation.isActiveRecurring) return null
        val start = parseLocalDate(donation.startDate) ?: return null
        val startMonth = YearMonth.from(start)
        val todayMonth = YearMonth.from(today)

        if (donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
            val targetMonths = effectiveCustomMonths(donation, start.monthValue).toHashSet()
            var cursorMonth = if (todayMonth.isAfter(startMonth)) todayMonth else startMonth
            // 最多向前掃描 36 個月（3 年）以涵蓋跨年與任意自訂月份組合
            repeat(36) {
                if (cursorMonth.monthValue in targetMonths) {
                    val candidate = effectiveDeductionDate(cursorMonth, donation.deductionDay)
                    if (!candidate.isBefore(today) && !candidate.isBefore(start) && !isPausedOn(donation, candidate)) {
                        return candidate
                    }
                }
                cursorMonth = cursorMonth.plusMonths(1L)
            }
            return null
        }

        val step = donation.frequency.intervalMonths.coerceAtLeast(1)
        val firstMonthDeduction = effectiveDeductionDate(startMonth, donation.deductionDay)
        val anchorMonth = if (firstMonthDeduction.isBefore(start)) {
            startMonth.plusMonths(1L)
        } else {
            startMonth
        }

        var cursorMonth = if (anchorMonth.isBefore(todayMonth)) {
            val monthsDiff = ChronoUnit.MONTHS.between(anchorMonth, todayMonth)
            val stepsPassed = monthsDiff / step.toLong()
            anchorMonth.plusMonths(stepsPassed * step.toLong())
        } else {
            anchorMonth
        }

        // 最多向前推進 24 個週期以防止異常資料無窮迴圈
        repeat(24) {
            val candidate = effectiveDeductionDate(cursorMonth, donation.deductionDay)
            if (!candidate.isBefore(today) && !candidate.isBefore(start) && !isPausedOn(donation, candidate)) {
                return candidate
            }
            cursorMonth = cursorMonth.plusMonths(step.toLong())
        }
        return null
    }

    /**
     * 判斷 [today] 是否命中該常態捐款已啟用的提醒時機（支援月／季／年／自訂月份實際下次扣款日）。
     */
    fun matchReminderLeadDay(
        donation: CharityDonation,
        today: LocalDate,
        enabledLeadDays: Set<ReminderLeadDay>
    ): Pair<ReminderLeadDay, LocalDate>? {
        if (!donation.isActiveRecurring || !donation.reminderEnabled || enabledLeadDays.isEmpty()) {
            return null
        }
        val upcoming = nextDeductionDate(donation, today) ?: return null
        val daysUntil = ChronoUnit.DAYS.between(today, upcoming).toInt()
        val matched = enabledLeadDays.firstOrNull { it.daysBefore == daysUntil } ?: return null
        return matched to upcoming
    }

    /**
     * 計算進行中常態捐款於指定月份 [referenceMonth] 的預計扣款金額（供「本月應繳」與「銀行帳單」歸戶）。
     */
    fun scheduledRecurringAmountInMonth(
        donation: CharityDonation,
        referenceMonth: YearMonth = YearMonth.now()
    ): Long {
        if (!donation.isActiveRecurring) return 0L
        val start = parseLocalDate(donation.startDate) ?: return 0L
        val startMonth = YearMonth.from(start)

        if (donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
            if (referenceMonth.isBefore(startMonth)) return 0L
            val targetMonths = effectiveCustomMonths(donation, start.monthValue)
            if (referenceMonth.monthValue !in targetMonths) return 0L
            val deductionDate = effectiveDeductionDate(referenceMonth, donation.deductionDay)
            if (deductionDate.isBefore(start) || isPausedOn(donation, deductionDate)) return 0L
            return amountForMonth(donation, referenceMonth)
        }

        val firstMonthDeduction = effectiveDeductionDate(startMonth, donation.deductionDay)
        val anchorMonth = if (firstMonthDeduction.isBefore(start)) {
            startMonth.plusMonths(1L)
        } else {
            startMonth
        }
        if (!isScheduledMonth(anchorMonth, referenceMonth, donation.frequency)) return 0L
        val deductionDate = effectiveDeductionDate(referenceMonth, donation.deductionDay)
        if (deductionDate.isBefore(start) || isPausedOn(donation, deductionDate)) return 0L
        return amountForMonth(donation, referenceMonth)
    }

    /**
     * 計算常態捐款的折算月均金額（月繳=1x、季繳÷3、年繳÷12、自訂月份=年次數÷12，供小精靈評估真實固定現金流負擔）。
     */
    fun monthlyEquivalentAmount(
        donation: CharityDonation,
        referenceMonth: YearMonth = YearMonth.now()
    ): Long {
        if (!donation.isActiveRecurring) return 0L
        val currentAmt = amountForMonth(donation, referenceMonth)
        return when (donation.frequency) {
            CharityDonationFrequency.MONTHLY -> currentAmt
            CharityDonationFrequency.QUARTERLY -> (currentAmt / 3.0).roundToLong()
            CharityDonationFrequency.YEARLY -> (currentAmt / 12.0).roundToLong()
            CharityDonationFrequency.CUSTOM_MONTHS -> {
                val perYear = donation.normalizedCustomMonths.size.coerceIn(1, 12)
                (currentAmt * perYear / 12.0).roundToLong()
            }
            CharityDonationFrequency.ONE_TIME -> 0L
        }
    }

    /**
     * 計算目前連續行善月數（Current Streak）與歷史最長連續月數（Longest Streak）。
     *
     * 設計巧思：若當月尚未到扣款日（例如每月 25 日扣款，而今天是月初 3 號），只要上個月有扣款，
     * 連續月數即從上個月無縫起算，避免使用者每次月初打開都誤以為連續紀錄中斷。
     */
    fun computeStreakMonths(
        occurrences: List<CharityDonationOccurrence>,
        referenceDate: LocalDate = LocalDate.now()
    ): Pair<Int, Int> {
        val donatedMonths = occurrences
            .map { YearMonth.from(it.date) }
            .distinct()
            .sorted()
        if (donatedMonths.isEmpty()) return 0 to 0

        val donatedSet = donatedMonths.toHashSet()
        val thisMonth = YearMonth.from(referenceDate)
        val startAnchor = when {
            thisMonth in donatedSet -> thisMonth
            thisMonth.minusMonths(1L) in donatedSet -> thisMonth.minusMonths(1L)
            else -> null
        }

        var currentStreak = 0
        if (startAnchor != null) {
            var cursor: YearMonth = startAnchor
            while (cursor in donatedSet) {
                currentStreak++
                cursor = cursor.minusMonths(1L)
            }
        }

        var longestStreak = 1
        var running = 1
        for (i in 1 until donatedMonths.size) {
            val prev = donatedMonths[i - 1]
            val curr = donatedMonths[i]
            if (prev.plusMonths(1L) == curr) {
                running++
                if (running > longestStreak) longestStreak = running
            } else {
                running = 1
            }
        }
        return currentStreak to maxOf(longestStreak, currentStreak)
    }

    /**
     * 計算指定年份之可抵稅彙整與各受贈機構年度明細。
     */
    fun calculateAnnualTaxSummary(
        occurrences: List<CharityDonationOccurrence>,
        year: Int
    ): CharityAnnualTaxSummary {
        val inYear = occurrences.filter { it.date.year == year }
        if (inYear.isEmpty()) {
            return CharityAnnualTaxSummary(
                year = year,
                totalAmount = 0L,
                recurringAmount = 0L,
                oneTimeAmount = 0L,
                donationCount = 0,
                orgBreakdowns = emptyList()
            )
        }
        val recurringAmt = inYear
            .filter { it.kind == CharityDonationKind.RECURRING }
            .sumOf { it.amount }
        val oneTimeAmt = inYear
            .filter { it.kind == CharityDonationKind.ONE_TIME }
            .sumOf { it.amount }
        val breakdowns = inYear
            .groupBy { it.organizationName.trim().ifEmpty { "Charity" } }
            .map { (orgName, rows) ->
                CharityOrgAnnualBreakdown(
                    organizationName = orgName,
                    totalAmount = rows.sumOf { it.amount },
                    donationCount = rows.size,
                    hasRecurring = rows.any { it.kind == CharityDonationKind.RECURRING }
                )
            }
            .sortedWith(compareByDescending<CharityOrgAnnualBreakdown> { it.totalAmount }.thenBy { it.organizationName })

        return CharityAnnualTaxSummary(
            year = year,
            totalAmount = recurringAmt + oneTimeAmt,
            recurringAmount = recurringAmt,
            oneTimeAmount = oneTimeAmt,
            donationCount = inYear.size,
            orgBreakdowns = breakdowns
        )
    }

    /**
     * 計算完整愛心公益組合摘要（包含每筆計算結果、歷史累積、連續月數與年度報稅彙整）。
     * 若傳入 [bankSettings]，信用卡常態捐款會自動套用對應銀行之信用卡扣款日作為單一真相源。
     */
    fun calculatePortfolio(
        donations: List<CharityDonation>,
        selectedYear: Int = LocalDate.now().year,
        referenceDate: LocalDate = LocalDate.now(),
        bankSettings: List<BankSetting> = emptyList()
    ): CharityPortfolioSummary {
        val referenceMonth = YearMonth.from(referenceDate)
        val allOccurrences = mutableListOf<CharityDonationOccurrence>()

        val computedItems = donations.map { rawDonation ->
            val donation = applyBankCreditCardDueDay(rawDonation, bankSettings)
            val realized = generateRealizedOccurrences(donation, throughDate = referenceDate)
            allOccurrences += realized
            val scheduledThisMonth = scheduledRecurringAmountInMonth(donation, referenceMonth)
            val monthlyEq = monthlyEquivalentAmount(donation, referenceMonth)
            val nextDate = nextDeductionDate(donation, referenceDate)
            val yearAmt = realized.filter { it.date.year == selectedYear }.sumOf { it.amount }
            CharityDonationComputedItem(
                donation = donation,
                cumulativeAmount = realized.sumOf { it.amount },
                completedCount = realized.size,
                currentMonthScheduledDue = scheduledThisMonth,
                monthlyEquivalent = monthlyEq,
                nextDeductionDate = nextDate,
                selectedYearAmount = yearAmt
            )
        }.let { sortPortfolioItems(it, CharitySortOption.DEFAULT) }

        val (currentStreak, longestStreak) = computeStreakMonths(allOccurrences, referenceDate)

        val availableYears = (
            allOccurrences.map { it.date.year } +
                donations.mapNotNull { parseLocalDate(it.startDate)?.year } +
                listOf(referenceDate.year)
            )
            .distinct()
            .sortedDescending()

        val safeSelectedYear = if (selectedYear in availableYears) selectedYear else referenceDate.year
        val annualSummary = calculateAnnualTaxSummary(allOccurrences, safeSelectedYear)

        val currentMonthRecurringItems = computedItems.filter { it.currentMonthScheduledDue > 0L }
        val currentMonthRecurringDueTotal = currentMonthRecurringItems.sumOf { it.currentMonthScheduledDue }
        val currentMonthOneTimeTotal = allOccurrences
            .filter {
                it.kind == CharityDonationKind.ONE_TIME &&
                    YearMonth.from(it.date) == referenceMonth
            }
            .sumOf { it.amount }

        return CharityPortfolioSummary(
            items = computedItems,
            lifetimeTotalAmount = allOccurrences.sumOf { it.amount },
            currentMonthRecurringDueTotal = currentMonthRecurringDueTotal,
            currentMonthTotalIncludingOneTime = currentMonthRecurringDueTotal + currentMonthOneTimeTotal,
            monthlyEquivalentRecurringTotal = computedItems.sumOf { it.monthlyEquivalent },
            activeRecurringCount = donations.count { it.isActiveRecurring },
            pausedRecurringCount = donations.count { it.isPausedRecurring },
            oneTimeCount = donations.count { !it.isRecurring },
            currentStreakMonths = currentStreak,
            longestStreakMonths = longestStreak,
            availableYears = availableYears,
            selectedYearSummary = annualSummary,
            currentMonthRecurringDueItems = currentMonthRecurringItems
        )
    }

    /**
     * 依指定 [sortOption] 對愛心捐款計算項目進行穩定排序（純函式，無副作用）。
     *
     * 為什麼集中在領域引擎實作排序邏輯：
     * 1. `calculatePortfolio` 與 `CharityScreen` 共用同一份規則（Single Source of Truth），避免預設排序與切換排序產生差異。
     * 2. 每一種排序皆補齊明確的次要排序鍵（tie-breaker，含機構名稱與 ID），確保相同金額或日期時卡片順序穩定不跳動。
     * 3. 除 [CharitySortOption.DEFAULT] 依狀態分組外，其餘模式皆跨狀態全局排序，方便直接比對金額與日期。
     */
    fun sortPortfolioItems(
        items: List<CharityDonationComputedItem>,
        sortOption: CharitySortOption
    ): List<CharityDonationComputedItem> {
        fun statusPriority(donation: CharityDonation): Int = when {
            donation.isActiveRecurring -> 0
            donation.isPausedRecurring -> 1
            else -> 2
        }

        fun parsedStartDateOrMin(item: CharityDonationComputedItem): LocalDate =
            parseLocalDate(item.donation.startDate) ?: LocalDate.MIN

        val comparator: Comparator<CharityDonationComputedItem> = when (sortOption) {
            CharitySortOption.DEFAULT ->
                compareBy<CharityDonationComputedItem> { statusPriority(it.donation) }
                    .thenBy { it.nextDeductionDate ?: LocalDate.MAX }
                    .thenByDescending { parsedStartDateOrMin(it) }
                    .thenBy { it.donation.organizationName }
                    .thenBy { it.donation.id }

            CharitySortOption.NEXT_DEDUCTION_ASC ->
                compareBy<CharityDonationComputedItem> { it.nextDeductionDate ?: LocalDate.MAX }
                    .thenByDescending { parsedStartDateOrMin(it) }
                    .thenBy { it.donation.organizationName }
                    .thenBy { it.donation.id }

            CharitySortOption.AMOUNT_DESC ->
                compareByDescending<CharityDonationComputedItem> { it.donation.amount }
                    .thenByDescending { it.cumulativeAmount }
                    .thenByDescending { parsedStartDateOrMin(it) }
                    .thenBy { it.donation.organizationName }
                    .thenBy { it.donation.id }

            CharitySortOption.CUMULATIVE_DESC ->
                compareByDescending<CharityDonationComputedItem> { it.cumulativeAmount }
                    .thenByDescending { it.donation.amount }
                    .thenByDescending { parsedStartDateOrMin(it) }
                    .thenBy { it.donation.organizationName }
                    .thenBy { it.donation.id }

            CharitySortOption.START_DATE_DESC ->
                compareByDescending<CharityDonationComputedItem> { parsedStartDateOrMin(it) }
                    .thenByDescending { it.donation.amount }
                    .thenBy { it.donation.organizationName }
                    .thenBy { it.donation.id }
        }
        return items.sortedWith(comparator)
    }

    /**
     * 產生「調整定額金額」後的新領域模型：
     * 若先前尚未建立金額歷程，會自動補上起捐月份之原始金額，再寫入新金額之生效年月，
     * 確保歷史月份的累積與報稅數字 100% 不被覆蓋。
     */
    fun applyAmountAdjustment(
        donation: CharityDonation,
        newAmount: Long,
        effectiveYearMonth: YearMonth,
        note: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): CharityDonation {
        val safeAmount = newAmount.coerceIn(1L, MAX_AMOUNT)
        val effectiveKey = formatYearMonth(effectiveYearMonth)
        val startYmKey = parseLocalDate(donation.startDate)
            ?.let { formatYearMonth(YearMonth.from(it)) }
            ?: effectiveKey

        val history = donation.amountHistory.toMutableList()
        if (history.isEmpty() && startYmKey < effectiveKey) {
            history += CharityAmountChange(
                effectiveYearMonth = startYmKey,
                amount = donation.amount.coerceAtLeast(1L),
                note = ""
            )
        }
        val existingIndex = history.indexOfFirst { it.effectiveYearMonth == effectiveKey }
        val updatedEntry = CharityAmountChange(
            effectiveYearMonth = effectiveKey,
            amount = safeAmount,
            note = note.trim().take(120)
        )
        if (existingIndex >= 0) {
            history[existingIndex] = updatedEntry
        } else {
            history += updatedEntry
        }
        val sortedHistory = history.sortedBy { it.effectiveYearMonth }
        val currentYm = YearMonth.now()
        val displayCurrentAmount = if (!effectiveYearMonth.isAfter(currentYm)) {
            safeAmount
        } else {
            // 若預約未來月份調額，仍先更新現行呈現金額為新目標或以最新生效額為準；此處以最新一筆歷史作為表單基準
            safeAmount
        }

        return donation.copy(
            amount = displayCurrentAmount,
            amountHistory = sortedHistory,
            updatedAt = nowMs
        )
    }

    /**
     * 暫停常態捐款：記錄暫停起始日，不清除歷史累積與過往暫停區間。
     */
    fun pauseDonation(
        donation: CharityDonation,
        pauseDate: LocalDate = LocalDate.now(),
        nowMs: Long = System.currentTimeMillis()
    ): CharityDonation {
        if (!donation.isRecurring || donation.status == CharityDonationStatus.PAUSED) return donation
        return donation.copy(
            status = CharityDonationStatus.PAUSED,
            pausedSince = formatDate(pauseDate),
            updatedAt = nowMs
        )
    }

    /**
     * 重啟已暫停之常態捐款：將此次暫停期間寫入 `pauseIntervals` 後切回 ACTIVE。
     */
    fun resumeDonation(
        donation: CharityDonation,
        resumeDate: LocalDate = LocalDate.now(),
        nowMs: Long = System.currentTimeMillis()
    ): CharityDonation {
        if (!donation.isRecurring || donation.status != CharityDonationStatus.PAUSED) return donation
        val pausedFrom = parseLocalDate(donation.pausedSince)
        val updatedIntervals = if (pausedFrom != null && resumeDate.isAfter(pausedFrom)) {
            (donation.pauseIntervals + CharityPauseInterval(
                pausedFrom = formatDate(pausedFrom),
                resumedAt = formatDate(resumeDate)
            )).sortedBy { it.pausedFrom }
        } else {
            donation.pauseIntervals
        }
        return donation.copy(
            status = CharityDonationStatus.ACTIVE,
            pausedSince = null,
            pauseIntervals = updatedIntervals,
            updatedAt = nowMs
        )
    }

    /**
     * 產生純文字格式之「年度捐款與可抵稅彙整摘要」，方便使用者一鍵複製貼到記事本或報稅核對。
     */
    fun formatAnnualTaxSummaryText(
        summary: CharityAnnualTaxSummary,
        isEnglish: Boolean
    ): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        fun twd(amount: Long) = "NT$${nf.format(amount)}"
        return buildString {
            if (isEnglish) {
                appendLine("DreamBar ${summary.year} Charity Donation Tax Summary")
                appendLine("Total Donated: ${twd(summary.totalAmount)} (${summary.donationCount} contributions)")
                appendLine("Recurring: ${twd(summary.recurringAmount)} | One-time: ${twd(summary.oneTimeAmount)}")
                if (summary.orgBreakdowns.isNotEmpty()) {
                    appendLine()
                    appendLine("By Organization:")
                    summary.orgBreakdowns.forEach { row ->
                        appendLine("- ${row.organizationName}: ${twd(row.totalAmount)} (${row.donationCount}x)")
                    }
                }
                appendLine()
                append("Note: Keep official receipts for itemized income tax deduction reference (subject to local tax rules).")
            } else {
                appendLine("夢想進度條 ${summary.year} 年度愛心捐款報稅彙整")
                appendLine("年度總捐款：${twd(summary.totalAmount)}（共 ${summary.donationCount} 筆）")
                appendLine("常態定額：${twd(summary.recurringAmount)} ｜ 單筆愛心：${twd(summary.oneTimeAmount)}")
                if (summary.orgBreakdowns.isNotEmpty()) {
                    appendLine()
                    appendLine("各受贈機構明細：")
                    summary.orgBreakdowns.forEach { row ->
                        appendLine("• ${row.organizationName}：${twd(row.totalAmount)}（${row.donationCount} 筆）")
                    }
                }
                appendLine()
                append("提醒：報稅時請依實際取得之合法公益收據為準（一般對合法公益團體捐贈列舉扣除上限通常為綜合所得總額 20%）。")
            }
        }
    }
}
