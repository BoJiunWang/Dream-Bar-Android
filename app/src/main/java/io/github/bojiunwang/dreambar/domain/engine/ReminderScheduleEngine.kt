package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ReminderNotificationEntry
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * 檔案層級：Domain / 圓夢繳款提醒日期計算與同銀行彙整引擎（純 Kotlin，無 Android 依賴）
 * 套用模式：Pure Domain Service / Strategy Pattern + Aggregator Pattern
 * 原生 API：java.time.LocalDate、java.time.YearMonth、java.time.temporal.ChronoUnit
 *
 * 為什麼這樣設計（Why）：
 * 1. 若把「今天是否為繳款日前 3 天／前 1 天／當天」寫死在 `PaymentReminderWorker` 內並只比對 `dayOfMonth`，
 *    遇到大小月（31 日收斂到 2/28、4/30）、跨月（2/26 提醒 3/1）或跨年（12/29 提醒 1/1）就會算錯。
 * 2. 同銀行於同一提醒時機常有多筆分期／常態扣款，抽成純函式 `groupDueRemindersByBank` 彙整，
 *    可確保背景排程通知與測試預覽共用完全一致的歸戶與排序邏輯，並直接以 JVM 單元測試鎖定正確性。
 */
object ReminderScheduleEngine {

    private val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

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

    /**
     * 將今天命中的分期項目與愛心公益常態扣款，依「銀行名稱（忽略大小寫與空白）＋提醒時機（前 3 天／前 1 天／當天）」
     * 彙整成逐銀行的 [BankReminderGroup] 清單，同銀行僅發送一條通知。
     *
     * @param alreadyDispatchedPredicate 外部傳入的當日去重判斷，已發送過的單筆項目會自動略過，避免同日重複打擾
     */
    fun groupDueRemindersByBank(
        installments: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        charityDonations: List<CharityDonation>,
        today: LocalDate,
        enabledLeadDays: Set<ReminderLeadDay>,
        unspecifiedBankLabel: String,
        charityFallbackGroupLabel: String,
        charityChannelLabelProvider: (CharityDonation) -> String = { it.bankName.trim() },
        alreadyDispatchedPredicate: (dedupKey: String) -> Boolean = { false }
    ): List<BankReminderGroup> {
        if (enabledLeadDays.isEmpty()) return emptyList()
        val dateKey = today.format(ISO_DATE_FMT)
        val bankMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim().lowercase() }

        data class GroupKey(val normalizedBank: String, val leadDay: ReminderLeadDay)
        data class MutableGroup(
            val displayBankName: String,
            val leadDay: ReminderLeadDay,
            val dueDateIso: String,
            val entries: MutableList<ReminderNotificationEntry> = mutableListOf()
        )

        val groups = linkedMapOf<GroupKey, MutableGroup>()

        // 1. 收集今日命中的進行中分期項目
        installments
            .distinctBy { it.id }
            .filter { !it.isPaidOff && it.reminderEnabled }
            .forEach { item ->
                val rawBank = item.bankName.trim()
                val bankKey = rawBank.lowercase()
                val bankSetting = bankMap[bankKey]
                val configuredDue = bankSetting?.paymentDueDay ?: item.billingDay
                val matchedLead = matchLeadDay(
                    today = today,
                    configuredDueDay = configuredDue,
                    enabledLeadDays = enabledLeadDays
                ) ?: return@forEach

                val dedupKey = entryDedupKey(dateKey, ReminderEntryType.INSTALLMENT, item.id, matchedLead)
                if (alreadyDispatchedPredicate(dedupKey)) return@forEach

                val displayBank = bankSetting?.bankName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: rawBank.ifBlank { unspecifiedBankLabel }
                val groupKey = GroupKey(displayBank.trim().lowercase(), matchedLead)
                val dueIso = nextDueDate(today, configuredDue).format(ISO_DATE_FMT)

                val bucket = groups.getOrPut(groupKey) {
                    MutableGroup(
                        displayBankName = displayBank,
                        leadDay = matchedLead,
                        dueDateIso = dueIso
                    )
                }
                bucket.entries += ReminderNotificationEntry(
                    id = item.id,
                    type = ReminderEntryType.INSTALLMENT,
                    title = item.itemName.trim().ifBlank { displayBank },
                    amount = item.currentPeriodAmount.coerceAtLeast(0L),
                    remainingPeriods = item.remainingPeriods,
                    totalPeriods = item.totalPeriods,
                    dueDateIso = dueIso,
                    subtitle = item.category
                )
            }

        // 2. 收集今日命中的愛心公益常態定額扣款（信用卡指定銀行時先自動對齊銀行信用卡扣款日，確保與同銀行分期同日彙整通知）
        charityDonations
            .distinctBy { it.id }
            .filter { it.isActiveRecurring && it.reminderEnabled }
            .forEach { rawDonation ->
                val donation = CharityDonationEngine.applyBankCreditCardDueDay(rawDonation, bankSettings)
                val (matchedLead, upcomingDate) = CharityDonationEngine.matchReminderLeadDay(
                    donation = donation,
                    today = today,
                    enabledLeadDays = enabledLeadDays
                ) ?: return@forEach

                val dedupKey = entryDedupKey(dateKey, ReminderEntryType.CHARITY_DONATION, donation.id, matchedLead)
                if (alreadyDispatchedPredicate(dedupKey)) return@forEach

                val rawBank = donation.bankName.trim()
                val matchedBankSetting = bankMap[rawBank.lowercase()]
                val displayBank = matchedBankSetting?.bankName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: rawBank.ifBlank { charityFallbackGroupLabel }
                val groupKey = GroupKey(displayBank.trim().lowercase(), matchedLead)
                val dueIso = upcomingDate.format(ISO_DATE_FMT)
                val dueAmount = CharityDonationEngine.amountForMonth(
                    donation = donation,
                    yearMonth = YearMonth.from(upcomingDate)
                )

                val bucket = groups.getOrPut(groupKey) {
                    MutableGroup(
                        displayBankName = displayBank,
                        leadDay = matchedLead,
                        dueDateIso = dueIso
                    )
                }
                bucket.entries += ReminderNotificationEntry(
                    id = donation.id,
                    type = ReminderEntryType.CHARITY_DONATION,
                    title = donation.organizationName.trim().ifBlank { charityFallbackGroupLabel },
                    amount = dueAmount.coerceAtLeast(0L),
                    remainingPeriods = null,
                    totalPeriods = null,
                    dueDateIso = dueIso,
                    subtitle = charityChannelLabelProvider(donation)
                )
            }

        // 每個銀行群組內依金額由高到低排序（同金額再依名稱），各群組依提醒急迫度與合計金額排序
        return groups.values
            .filter { it.entries.isNotEmpty() }
            .map { bucket ->
                BankReminderGroup(
                    bankName = bucket.displayBankName,
                    leadDay = bucket.leadDay,
                    dueDateIso = bucket.dueDateIso,
                    entries = bucket.entries.sortedWith(
                        compareByDescending<ReminderNotificationEntry> { it.amount }
                            .thenBy { it.title }
                    )
                )
            }
            .sortedWith(
                compareBy<BankReminderGroup> { it.leadDay.daysBefore }
                    .thenByDescending { it.totalAmount }
                    .thenBy { it.bankName }
            )
    }

    /**
     * 產生單筆子項目的當日推播去重鍵，確保同日重跑背景任務不會重複發送同一筆提醒。
     */
    fun entryDedupKey(
        dateKey: String,
        type: ReminderEntryType,
        entryId: String,
        leadDay: ReminderLeadDay
    ): String = when (type) {
        ReminderEntryType.INSTALLMENT -> "${dateKey}_${entryId}_${leadDay.dispatchTag}"
        ReminderEntryType.CHARITY_DONATION -> "${dateKey}_charity_${entryId}_${leadDay.dispatchTag}"
    }

    /**
     * 供「工具箱 → 發送測試通知」建立可點擊開啟清單 Dialog 的真實預覽群組：
     * 若使用者已有進行中分期，優先挑選項目最多的銀行作為真實示範；否則建立雙語範例清單。
     */
    fun buildTestPreviewGroup(
        installments: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        isEnglish: Boolean,
        today: LocalDate = LocalDate.now()
    ): BankReminderGroup {
        val active = installments.filter { !it.isPaidOff }
        if (active.isNotEmpty()) {
            val bankMap = bankSettings
                .filter { it.bankName.isNotBlank() }
                .associateBy { it.bankName.trim().lowercase() }
            val topBankEntries = active
                .groupBy { it.bankName.trim().ifBlank { if (isEnglish) "Dream Bank" else "夢想銀行" }.lowercase() }
                .values
                .maxWithOrNull(compareBy<List<InstallmentItem>> { it.size }.thenBy { list -> list.sumOf { it.currentPeriodAmount } })
                .orEmpty()
            val sampleItem = topBankEntries.first()
            val rawBank = sampleItem.bankName.trim().ifBlank { if (isEnglish) "Dream Bank" else "夢想銀行" }
            val configuredBank = bankMap[rawBank.lowercase()]
            val displayBank = configuredBank?.bankName?.trim()?.takeIf { it.isNotEmpty() } ?: rawBank
            val dueDay = configuredBank?.paymentDueDay ?: sampleItem.billingDay
            val dueIso = nextDueDate(today, dueDay).format(ISO_DATE_FMT)
            return BankReminderGroup(
                bankName = displayBank,
                leadDay = ReminderLeadDay.THREE_DAYS_BEFORE,
                dueDateIso = dueIso,
                entries = topBankEntries
                    .sortedByDescending { it.currentPeriodAmount }
                    .map { item ->
                        ReminderNotificationEntry(
                            id = item.id,
                            type = ReminderEntryType.INSTALLMENT,
                            title = item.itemName,
                            amount = item.currentPeriodAmount.coerceAtLeast(0L),
                            remainingPeriods = item.remainingPeriods,
                            totalPeriods = item.totalPeriods,
                            dueDateIso = dueIso,
                            subtitle = item.category
                        )
                    },
                isTestPreview = true
            )
        }

        val fallbackDue = today.plusDays(3).format(ISO_DATE_FMT)
        return BankReminderGroup(
            bankName = if (isEnglish) "Sample Bank" else "範例銀行",
            leadDay = ReminderLeadDay.THREE_DAYS_BEFORE,
            dueDateIso = fallbackDue,
            entries = if (isEnglish) {
                listOf(
                    ReminderNotificationEntry(
                        id = "sample_1",
                        type = ReminderEntryType.INSTALLMENT,
                        title = "MacBook Pro 14\"",
                        amount = 4_500L,
                        remainingPeriods = 6,
                        totalPeriods = 12,
                        dueDateIso = fallbackDue
                    ),
                    ReminderNotificationEntry(
                        id = "sample_2",
                        type = ReminderEntryType.INSTALLMENT,
                        title = "Coffee Machine",
                        amount = 1_200L,
                        remainingPeriods = 3,
                        totalPeriods = 6,
                        dueDateIso = fallbackDue
                    )
                )
            } else {
                listOf(
                    ReminderNotificationEntry(
                        id = "sample_1",
                        type = ReminderEntryType.INSTALLMENT,
                        title = "家電圓夢計畫",
                        amount = 2_636L,
                        remainingPeriods = 6,
                        totalPeriods = 12,
                        dueDateIso = fallbackDue
                    ),
                    ReminderNotificationEntry(
                        id = "sample_2",
                        type = ReminderEntryType.INSTALLMENT,
                        title = "居家質感升級",
                        amount = 1_388L,
                        remainingPeriods = 10,
                        totalPeriods = 12,
                        dueDateIso = fallbackDue
                    )
                )
            },
            isTestPreview = true
        )
    }
}
