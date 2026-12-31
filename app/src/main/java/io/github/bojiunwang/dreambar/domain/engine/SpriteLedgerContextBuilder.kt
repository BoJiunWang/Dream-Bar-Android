package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailySpriteWhisper
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：Domain / 圓夢小精靈深度財務分析上下文建構器（Pure Kotlin）
 * 套用模式：Builder Pattern（專責組裝傳入 Firebase Server Prompt Templates 的結構化變數 Map）
 *
 * 為什麼這樣設計（Why）：
 * 導入 Firebase AI Logic Server Prompt Templates 後，所有系統提示詞、六種語氣人設與 JSON Schema
 * 皆集中託管於 Firebase Console 雲端模板，客戶端不再保留任何硬編碼 Prompt 文案。
 * 本建構器專責將本地確定性帳本摘要（含今日銀行結帳／繳款日、各銀行尚欠分期、築巢房貸、愛心公益、
 * 日常小帳與多元收入）、短別名白名單、觸發器、What-If 試算結果、學習記憶與安全過濾後的自訂口吻，
 * 組裝為乾淨且可單元測試的 `Map<String, Any>` 輸入變數。
 */
object SpriteLedgerContextBuilder {

    /**
     * 組裝傳送至 Firebase Server Prompt Template（`dream-sprite-structured-v1` 等）的完整輸入變數 Map。
     *
     * 新手重點：Firebase AI Logic SDK 會將 `inputs: Map<String, Any>` 序列化為 JSON 物件，
     * 並套入雲端 Dotprompt 模板中的 `{{language}}`、`{{voiceStyle}}`、`{{ledgerDigest}}` 等 Handlebars 變數。
     */
    fun buildStructuredTemplateInputs(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String? = null,
        whatIfScenario: WhatIfScenario? = null
    ): Map<String, Any> {
        val isEn = snapshot.language == AppLanguage.EN
        val enrichedDigest = buildString {
            appendLine(buildLedgerDigest(snapshot))
            appendLine()
            append(buildTriggersAndAliasesDigest(analysisBundle))
        }.trim()

        val coachMemory = CoachLearningProfileEngine.buildPromptMemorySummary(
            profile = snapshot.coachProfile,
            language = snapshot.language
        )
        val safeCustomNote = SpriteStyleGuard.sanitizeCustomStyleNote(snapshot.customStyleNote)
        val recentBibleRefs = if (snapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
            SpriteStyleGuard.formatRecentBibleRefs(
                recentBibleRefs = snapshot.recentBibleRefs,
                language = snapshot.language
            )
        } else {
            ""
        }
        val priorityTriggers = analysisBundle.triggers
            .take(3)
            .joinToString("\n") { "- [${it.type.name} | alias=${it.recordAlias ?: "NONE"}] ${it.summaryForPrompt}" }

        val whatIfContext = whatIfScenario?.let {
            buildWhatIfContext(it, isEn, NumberFormat.getNumberInstance(Locale.US))
        }.orEmpty()

        val previousSummary = previousSpeech?.trim()?.take(520).orEmpty()
        val recentDecisionKeys = snapshot.recentAnsweredDecisionKeys
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)
            .joinToString(", ")

        return linkedMapOf(
            "language" to if (isEn) "en" else "zh-TW",
            "voiceStyle" to snapshot.voiceStyle.name,
            "customStyleNote" to safeCustomNote,
            "recentBibleRefs" to recentBibleRefs,
            "lens" to lens.name,
            "ledgerDigest" to enrichedDigest,
            "coachMemory" to coachMemory,
            "priorityTriggers" to priorityTriggers,
            "whatIfContext" to whatIfContext,
            "previousSpeechSummary" to previousSummary,
            "microDecisionAnsweredToday" to snapshot.microDecisionAnsweredToday,
            "recentAnsweredDecisionKeys" to recentDecisionKeys
        )
    }

    internal fun buildWhatIfContext(
        scenario: WhatIfScenario,
        isEn: Boolean,
        fmt: NumberFormat
    ): String = when (scenario) {
        is WhatIfScenario.MortgageExtraPrepayment -> {
            val strategyLabel = if (scenario.strategy == PrepaymentStrategy.SHORTEN_TERM) {
                if (isEn) "Shorten Loan Term" else "縮短期數"
            } else {
                if (isEn) "Reduce Monthly Payment" else "降低月付金"
            }
            if (isEn) {
                "What-If Mortgage Extra Prepayment Simulation for '${scenario.loanName}': " +
                    "extraAmount=NT$${fmt.format(scenario.extraAmount)}, strategy=$strategyLabel, " +
                    "interestSaved=NT$${fmt.format(scenario.interestSavedDelta)}, monthsSaved=${scenario.monthsSavedDelta}, " +
                    "monthlyPaymentBefore=NT$${fmt.format(scenario.beforeMonthlyPayment)}, after=NT$${fmt.format(scenario.afterMonthlyPayment)}, " +
                    "inLockIn=${scenario.isInLockIn}, estimatedPenalty=NT$${fmt.format(scenario.estimatedPenalty)}, " +
                    "netBenefit=NT$${fmt.format(scenario.netBenefit)}, newPayoff=${scenario.newPayoffYearMonth ?: "N/A"}."
            } else {
                "房貸提前還本 What-If 試算「${scenario.loanName}」：" +
                    "額外投入 NT$${fmt.format(scenario.extraAmount)}、策略=${strategyLabel}、" +
                    "預估省息 NT$${fmt.format(scenario.interestSavedDelta)}、縮短期數 ${scenario.monthsSavedDelta} 個月、" +
                    "月付變化 NT$${fmt.format(scenario.beforeMonthlyPayment)} → NT$${fmt.format(scenario.afterMonthlyPayment)}、" +
                    "是否在綁約期=${scenario.isInLockIn}、預估違約金 NT$${fmt.format(scenario.estimatedPenalty)}、" +
                    "淨效益 NT$${fmt.format(scenario.netBenefit)}、新清償日=${scenario.newPayoffYearMonth ?: "未變"}。"
            }
        }

        is WhatIfScenario.InstallmentPayoffPreview -> if (isEn) {
            "Installment Payoff Cashflow Preview for '${scenario.itemName}': " +
                "remainingAmount=NT$${fmt.format(scenario.remainingAmount)}, freedMonthly=NT$${fmt.format(scenario.freedMonthlyAmount)}, " +
                "totalMonthlyOutflow NT$${fmt.format(scenario.beforeTotalMonthlyOutflow)} -> NT$${fmt.format(scenario.afterTotalMonthlyOutflow)}."
        } else {
            "分期結清現金流預覽「${scenario.itemName}」：" +
                "剩餘金額 NT$${fmt.format(scenario.remainingAmount)}、每月釋放 NT$${fmt.format(scenario.freedMonthlyAmount)}、" +
                "總月支出 NT$${fmt.format(scenario.beforeTotalMonthlyOutflow)} → NT$${fmt.format(scenario.afterTotalMonthlyOutflow)}。"
        }

        is WhatIfScenario.NewInstallmentStressTest -> if (isEn) {
            val beforeRatio = scenario.beforeBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A"
            val afterRatio = scenario.afterBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A"
            "New Installment What-If Stress Test: " +
                "totalAmount=NT$${fmt.format(scenario.simulatedTotalAmount)}, periods=${scenario.simulatedPeriods}, " +
                "monthlyDelta=+NT$${fmt.format(scenario.monthlyDelta)}, combinedMonthlyOutflow " +
                "NT$${fmt.format(scenario.beforeCombinedMonthlyOutflow)} -> NT$${fmt.format(scenario.afterCombinedMonthlyOutflow)}, " +
                "burdenRatio $beforeRatio -> $afterRatio, estPayoff=${scenario.payoffMonthLabel}."
        } else {
            val beforeRatio = scenario.beforeBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "未設定月收入"
            val afterRatio = scenario.afterBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "未設定月收入"
            "模擬新增一筆分期壓力測試：" +
                "總額 NT$${fmt.format(scenario.simulatedTotalAmount)}、分 ${scenario.simulatedPeriods} 期、" +
                "每月新增負擔 +NT$${fmt.format(scenario.monthlyDelta)}、" +
                "總月支出 NT$${fmt.format(scenario.beforeCombinedMonthlyOutflow)} → NT$${fmt.format(scenario.afterCombinedMonthlyOutflow)}、" +
                "月負擔比 $beforeRatio → $afterRatio、預計繳至 ${scenario.payoffMonthLabel}。"
        }
    }

    internal fun buildTriggersAndAliasesDigest(bundle: DebtAnalysisBundle): String {
        val sb = StringBuilder()
        sb.appendLine("[Record Alias Allowlist]")
        if (bundle.aliases.isEmpty()) {
            sb.appendLine("- NONE (ledger is empty)")
        } else {
            bundle.aliases.forEach { entry ->
                sb.appendLine("- ${entry.alias} (${entry.recordType.name}): ${entry.displayName} — ${entry.subtitle}")
            }
        }
        sb.appendLine()
        sb.appendLine("[Deterministic On-Device Triggers]")
        if (bundle.triggers.isEmpty()) {
            sb.appendLine("- None")
        } else {
            bundle.triggers.forEach { t ->
                sb.appendLine("- severity=${t.severity} | type=${t.type.name} | alias=${t.recordAlias ?: "NONE"} | ${t.summaryForPrompt}")
            }
        }
        return sb.toString().trim()
    }

    /**
     * 從今日已產生的語錄清單整理「頭尾保留型」避重摘要。
     *
     * 為什麼這樣設計（Why）：
     * 舊版只擷取每則前 60 字，但小精靈回覆開頭通常是溫暖同理，核心財務建議與引用經文往往落在中後段，
     * 導致 Gemini 根本看不到前面已經引過哪些金句與建議。此函式改為取最近 5 則，並對較長語錄同時保留
     * 「開頭 45 字 + 後半段 65 字」，讓模型能精準避開已講過的開頭、觀點與結尾金句。
     */
    fun buildPreviousSpeechSummary(whispers: List<DailySpriteWhisper>): String? {
        if (whispers.isEmpty()) return null
        return whispers
            .takeLast(5)
            .mapNotNull { whisper ->
                val normalized = whisper.text
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (normalized.isEmpty()) {
                    null
                } else if (normalized.length <= 110) {
                    normalized
                } else {
                    "${normalized.take(45)}…${normalized.takeLast(65)}"
                }
            }
            .joinToString(" / ")
            .takeIf { it.isNotBlank() }
    }

    fun buildLedgerDigest(snapshot: SpriteLedgerSnapshot): String {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val isEn = snapshot.language == AppLanguage.EN
        val today = snapshot.todayDate
        val sb = StringBuilder()

        sb.appendLine("Today's Date: $today (Day ${today.dayOfMonth} of month)")

        val active = snapshot.activeInstallments
        val mp = snapshot.mortgagePortfolio

        // 1. 今日與近日（未來 5 天內）銀行結帳日／繳款日／房貸扣款日提醒
        val calendarEvents = buildBankCalendarEvents(snapshot, today, fmt)
        if (calendarEvents.isEmpty()) {
            sb.appendLine("Today & Upcoming (next 5 days) Bank Calendar: No bank closing/due/mortgage payment date in the next 5 days.")
        } else {
            sb.appendLine("Today & Upcoming (next 5 days) Bank Calendar Alerts:")
            calendarEvents.forEach { sb.appendLine("- $it") }
        }

        // 2. 逐銀行深入彙整（每間銀行結帳日、繳款日、尚欠分期總額、筆數、本月應繳、房貸餘額）
        val perBankSummary = buildPerBankBreakdown(snapshot, fmt)
        if (perBankSummary.isNotEmpty()) {
            sb.appendLine("Per-Bank Debt & Billing Schedule Breakdown (sorted by total remaining installment debt):")
            perBankSummary.forEach { sb.appendLine("- $it") }
        }

        // 3. 分期總覽與即將釋放現金流
        val progressPct = (snapshot.installmentOverallProgress * 100f).roundToInt()
        val totalActiveInterest = active.sumOf { it.totalInterestAmount }
        val interestBearingCount = active.count { it.hasInterest }
        val almostDoneItems = active.filter { it.remainingPeriods in 1..2 }
        val almostDoneFreed = almostDoneItems.sumOf { it.currentPeriodAmount }

        sb.appendLine(
            "Installments Overview: active=${snapshot.installmentActiveCount}, paidOff=${snapshot.installmentPaidOffCount}, " +
                "monthlyDue=NT$${fmt.format(snapshot.installmentMonthlyDue)}, remainingTotal=NT$${fmt.format(snapshot.installmentRemainingDebt)}, " +
                "overallPayoffProgress=${progressPct}%, nextMonthFreed=NT$${fmt.format(snapshot.installmentNextMonthFreed)}, " +
                "freedWithin2Months=NT$${fmt.format(almostDoneFreed)} (${almostDoneItems.size} items), " +
                "interestBearingItems=${interestBearingCount} (totalInterest=NT$${fmt.format(totalActiveInterest)}), " +
                "estPayoffMonth=${snapshot.installmentEstimatedPayoffMonth ?: "All Clear"}"
        )

        if (active.isEmpty()) {
            sb.appendLine("Active Installment Items: None (0 active items).")
        } else {
            val totalMonthlyInst = snapshot.installmentMonthlyDue.coerceAtLeast(1L)
            val categoryBreakdown = active
                .groupBy { InstallmentCategory.displayLabel(it.category, isEnglish = isEn) }
                .map { (label, items) ->
                    val monthly = items.sumOf { it.currentPeriodAmount }
                    val remaining = items.sumOf { it.remainingAmount }
                    val sharePct = (monthly.toDouble() / totalMonthlyInst.toDouble() * 100.0).roundToInt()
                    Triple(label, monthly, "count=${items.size}, monthly=NT$${fmt.format(monthly)} (${sharePct}%), remaining=NT$${fmt.format(remaining)}")
                }
                .sortedByDescending { it.second }

            sb.appendLine("Category Breakdown (by monthly installment share):")
            categoryBreakdown.take(6).forEach { (label, _, detail) ->
                sb.appendLine("- $label: $detail")
            }

            if (almostDoneItems.isNotEmpty()) {
                val soonText = almostDoneItems
                    .sortedBy { it.remainingPeriods }
                    .take(5)
                    .joinToString("; ") { "${it.itemName} (${it.bankName}, ${it.remainingPeriods} left, NT$${fmt.format(it.currentPeriodAmount)}/mo)" }
                sb.appendLine("Graduating Soon (1-2 periods left): $soonText")
            }

            sb.appendLine("Active Installment Items (up to 18 highest remaining):")
            active
                .sortedByDescending { it.remainingAmount }
                .take(18)
                .forEach { item ->
                    val cat = InstallmentCategory.displayLabel(item.category, isEnglish = isEn)
                    val ratePart = if (item.hasInterest) ", APR=${String.format(Locale.US, "%.2f", item.interestRate)}%" else ", 0%"
                    val sanitizedNote = DebtInsightTriggerEngine.sanitizeNoteForCloud(item.notes)
                    val notePart = sanitizedNote.takeIf { it.isNotEmpty() }?.let { ", note=$it" }.orEmpty()
                    sb.appendLine(
                        "- ${item.itemName} | category=$cat | bank=${item.bankName} | " +
                            "monthly=NT$${fmt.format(item.currentPeriodAmount)} | " +
                            "progress=${item.paidPeriods}/${item.totalPeriods} (left ${item.remainingPeriods}) | " +
                            "remaining=NT$${fmt.format(item.remainingAmount)}$ratePart$notePart"
                    )
                }
        }

        // 4. 築巢房貸城堡進度
        if (mp.loanSummaries.isEmpty()) {
            sb.appendLine("Dream Nest (Mortgages): None recorded.")
        } else {
            val castlePct = String.format(Locale.US, "%.1f", mp.overallOwnershipProgress * 100f)
            val interestSharePct = if (mp.totalMonthlyPayment > 0L) {
                (mp.totalMonthlyInterest.toDouble() / mp.totalMonthlyPayment.toDouble() * 100.0).roundToInt()
            } else {
                0
            }
            sb.appendLine(
                "Dream Nest Summary: loans=${mp.loanSummaries.size}, castleOwned=${castlePct}%, " +
                    "monthlyTotal=NT$${fmt.format(mp.totalMonthlyPayment)} " +
                    "(principal=NT$${fmt.format(mp.totalMonthlyPrincipal)}, interest=NT$${fmt.format(mp.totalMonthlyInterest)}, interestShare=${interestSharePct}%), " +
                    "remainingPrincipal=NT$${fmt.format(mp.totalRemainingPrincipal)}, " +
                    "weightedAvgRate=${String.format(Locale.US, "%.3f", mp.weightedAverageRate)}%, " +
                    "interestSavedSoFar=NT$${fmt.format(mp.totalInterestSaved)}, maxMonthsSaved=${mp.maxMonthsSaved}"
            )
            mp.loanSummaries.take(6).forEach { summary ->
                val l = summary.loan
                val pct = String.format(Locale.US, "%.1f", summary.ownershipProgress * 100f)
                val statusTag = when {
                    summary.isNotStarted ->
                        " [Not Disbursed Yet; starts ${l.startDate}, upcomingMonthly=NT$${fmt.format(summary.upcomingPeriodPayment)}]"
                    summary.isInGracePeriod -> " [In Grace Period]"
                    else -> ""
                }
                sb.appendLine(
                    "- ${l.loanName} (${l.bankName})$statusTag | paymentDay=${l.paymentDay} | owned=${pct}% | " +
                        "monthly=NT$${fmt.format(summary.effectiveCurrentMonthPayment)} | " +
                        "rate=${String.format(Locale.US, "%.3f", summary.currentAnnualRate)}% | " +
                        "remaining=NT$${fmt.format(summary.remainingPrincipal)} | estPayoff=${summary.estimatedPayoffYearMonth ?: "Paid Off"}"
                )
            }
        }

        // 5. 愛心公益捐款摘要（長期行善，非負債亦非衝動消費）
        val cp = snapshot.charityPortfolio
        if (cp.items.isNotEmpty()) {
            sb.appendLine(
                "Charity Donations (Long-term Goodwill — NEVER classify as debt or impulse spending; celebrate kindness & streak warmly while factoring fixed recurring outflow objectively into monthly cashflow): " +
                    "activeRecurring=${cp.activeRecurringCount}, pausedRecurring=${cp.pausedRecurringCount}, oneTimeRecords=${cp.oneTimeCount}, " +
                    "currentMonthDue=NT$${fmt.format(cp.currentMonthRecurringDueTotal)}, " +
                    "monthlyEquivalentRecurring=NT$${fmt.format(cp.monthlyEquivalentRecurringTotal)}/mo, " +
                    "lifetimeTotal=NT$${fmt.format(cp.lifetimeTotalAmount)}, " +
                    "selectedYearTotal(${cp.selectedYearSummary.year})=NT$${fmt.format(cp.selectedYearSummary.totalAmount)}, " +
                    "currentStreak=${cp.currentStreakMonths} consecutive month(s) (longest=${cp.longestStreakMonths})."
            )
            cp.items.take(8).forEach { computed ->
                val d = computed.donation
                val nextStr = computed.nextDeductionDate?.toString() ?: "N/A"
                val customMonthsTag = if (d.frequency == io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency.CUSTOM_MONTHS &&
                    d.normalizedCustomMonths.isNotEmpty()
                ) {
                    " | customMonths=${d.normalizedCustomMonths.joinToString(",")}"
                } else {
                    ""
                }
                sb.appendLine(
                    "- ${d.organizationName} | kind=${d.kind.name} | freq=${d.frequency.name}$customMonthsTag | status=${d.status.name} | " +
                        "amount=NT$${fmt.format(d.amount)} | lifetimeOrgTotal=NT$${fmt.format(computed.cumulativeAmount)} | " +
                        "nextDeduction=$nextStr" +
                        (d.bankName.trim().takeIf { it.isNotEmpty() }?.let { " | bank=$it" }.orEmpty())
                )
            }
        }

        // 5.5 一般日常記帳本月深度摘要（預算與日均零用金、月對月趨勢、固定開銷佔比、付款與銀行歸戶、前 5 大筆與高頻熱點）
        val dp = snapshot.dailyExpensePortfolio
        if (dp.monthExpenseCount > 0 || dp.hasBudget || dp.activeRecurringCount > 0) {
            val budgetPart = if (dp.hasBudget) {
                val pct = (dp.budgetUsageRatio * 100f).roundToInt()
                val detail = when {
                    dp.overBudgetAmount > 0L -> "overBy=NT$${fmt.format(dp.overBudgetAmount)}"
                    dp.suggestedDailyAllowance != null && dp.remainingDaysInMonth > 0 ->
                        "remaining=NT$${fmt.format(dp.remainingBudget)}, remainingDays=${dp.remainingDaysInMonth}, suggestedDailyAllowance=NT$${fmt.format(dp.suggestedDailyAllowance)}/day"
                    else -> "remaining=NT$${fmt.format(dp.remainingBudget)}"
                }
                "budget=NT$${fmt.format(dp.monthlyBudget!!)} (used=${pct}%, status=${dp.budgetStatus.name}, $detail)"
            } else {
                "budget=unset"
            }

            val recurringPart = if (dp.activeRecurringCount > 0) {
                val recurringSharePct = if (dp.monthDailyExpenseTotal > 0L) {
                    (dp.recurringMonthlyEstimate.toDouble() / dp.monthDailyExpenseTotal.toDouble() * 100.0)
                        .roundToInt()
                        .coerceIn(0, 100)
                } else {
                    0
                }
                val discretionaryEst = (dp.monthDailyExpenseTotal - dp.recurringMonthlyEstimate).coerceAtLeast(0L)
                "activeRecurringTemplates=${dp.activeRecurringCount} (estFixedDaily=NT$${fmt.format(dp.recurringMonthlyEstimate)}/mo, " +
                    "fixedShare=${recurringSharePct}%, discretionarySpend=NT$${fmt.format(discretionaryEst)})"
            } else {
                "activeRecurringTemplates=0"
            }

            sb.appendLine(
                "Daily Living Expenses (Non-installment daily spend — do NOT classify as installment debt): " +
                    "currentMonthTotal=NT$${fmt.format(dp.monthDailyExpenseTotal)} (${dp.monthDailyExpenseCount} items, nonCreditCard=NT$${fmt.format(dp.nonCreditCardTotal)}), " +
                    "$budgetPart, $recurringPart"
            )

            // 月對月趨勢與前幾個月均值比較（純本地確定性精算，零幻覺）
            if (dp.monthlyTrend.size >= 2) {
                val prevPoint = dp.monthlyTrend[dp.monthlyTrend.size - 2]
                val currPoint = dp.monthlyTrend.last()
                val prevTotal = prevPoint.totalAmount
                val currTotal = currPoint.totalAmount
                val priorNonZero = dp.monthlyTrend.dropLast(1).filter { it.totalAmount > 0L }
                val avgPart = if (priorNonZero.isNotEmpty()) {
                    val avgVal = priorNonZero.sumOf { it.totalAmount } / priorNonZero.size
                    ", prior${priorNonZero.size}MoAvg=NT$${fmt.format(avgVal)}"
                } else {
                    ""
                }
                val momPart = if (prevTotal > 0L) {
                    val diff = currTotal - prevTotal
                    val pct = (diff.toDouble() / prevTotal.toDouble()) * 100.0
                    val sign = if (diff >= 0L) "+" else "-"
                    val absDiff = kotlin.math.abs(diff)
                    "lastMonth(${prevPoint.yearMonthKey})=NT$${fmt.format(prevTotal)} -> " +
                        "thisMonth(${currPoint.yearMonthKey})=NT$${fmt.format(currTotal)} " +
                        "(${sign}NT$${fmt.format(absDiff)}, ${sign}${String.format(Locale.US, "%.1f", kotlin.math.abs(pct))}%)$avgPart"
                } else {
                    "lastMonth(${prevPoint.yearMonthKey})=NT$0 -> thisMonth(${currPoint.yearMonthKey})=NT$${fmt.format(currTotal)}$avgPart"
                }
                sb.appendLine("- Daily Spend Trend (MoM): $momPart")
            }

            if (dp.categoryBreakdown.isNotEmpty()) {
                val topDailyCats = dp.categoryBreakdown.take(5).joinToString(", ") { row ->
                    val label = DailyExpenseCategory.displayLabel(row.category, isEnglish = isEn)
                    "$label=NT$${fmt.format(row.totalAmount)}(${(row.ratio * 100f).roundToInt()}%, ${row.count} items)"
                }
                sb.appendLine("- Daily Category Breakdown: $topDailyCats")
            }

            // 付款方式分佈與各銀行一次付清信用卡歸戶
            val nonZeroMethods = dp.paymentMethodTotals
                .filterValues { it > 0L }
                .entries
                .sortedByDescending { it.value }
            if (nonZeroMethods.isNotEmpty()) {
                val methodText = nonZeroMethods.joinToString(", ") { (method, total) ->
                    "${method.name}=NT$${fmt.format(total)}"
                }
                val bankCardPart = if (dp.creditCardBankTotals.isNotEmpty()) {
                    val banksText = dp.creditCardBankTotals.entries
                        .sortedByDescending { it.value }
                        .take(6)
                        .joinToString(", ") { (bank, total) ->
                            val cnt = dp.creditCardBankCounts[bank] ?: 0
                            "$bank=NT$${fmt.format(total)} (${cnt} items)"
                        }
                    " | CreditCardByBank=[$banksText]"
                } else {
                    ""
                }
                sb.appendLine("- Daily Payment Mix: $methodText$bankCardPart")
            }

            val allMonthDailyExpenses = dp.dayGroups.flatMap { it.expenses }
            if (allMonthDailyExpenses.isNotEmpty()) {
                // 前 5 大單筆日常消費（對應白名單別名 D1..D5，長數字一律脫敏）
                val top5 = allMonthDailyExpenses
                    .sortedByDescending { it.amount }
                    .take(5)
                sb.appendLine("- Top Single Daily Expenses This Month (aliases D1..D${top5.size}):")
                top5.forEachIndexed { idx, exp ->
                    val alias = "D${idx + 1}"
                    val safeTitle = DebtInsightTriggerEngine.sanitizeNoteForCloud(exp.title)
                        .ifEmpty { DailyExpenseCategory.displayLabel(exp.category, isEnglish = isEn) }
                    val cat = DailyExpenseCategory.displayLabel(exp.category, isEnglish = isEn)
                    val payTag = if (exp.paymentMethod == DailyPaymentMethod.CREDIT_CARD && exp.bankName.isNotBlank()) {
                        "CREDIT_CARD(${exp.bankName.trim()})"
                    } else {
                        exp.paymentMethod.name
                    }
                    val sanitizedNote = DebtInsightTriggerEngine.sanitizeNoteForCloud(exp.notes)
                    val notePart = sanitizedNote.takeIf { it.isNotEmpty() }?.let { " | note=$it" }.orEmpty()
                    sb.appendLine(
                        "  * [$alias] $safeTitle | cat=$cat | ${DailyExpenseEngine.formatSignedTwd(exp.amount)} | date=${exp.expenseDate.take(10)} | pay=$payTag$notePart"
                    )
                }

                // 高頻重複消費熱點（拿鐵因子：本月出現 >= 2 次的前 3 名品項）
                val highFreqHotspots = allMonthDailyExpenses
                    .groupBy { it.title.trim().lowercase(Locale.ROOT) }
                    .filter { (key, list) -> key.isNotEmpty() && list.size >= 2 }
                    .map { (_, list) ->
                        val rawName = list.first().title
                        val safeName = DebtInsightTriggerEngine.sanitizeNoteForCloud(rawName).ifEmpty { rawName.take(24) }
                        val sum = list.sumOf { it.amount }
                        val avg = sum / list.size
                        Triple(safeName, list.size, sum to avg)
                    }
                    .sortedWith(compareByDescending<Triple<String, Int, Pair<Long, Long>>> { it.third.first }.thenByDescending { it.second })
                    .take(3)
                if (highFreqHotspots.isNotEmpty()) {
                    val hotspotText = highFreqHotspots.joinToString("; ") { (name, count, totals) ->
                        "$name (${count}x, total=NT$${fmt.format(totals.first)}, avg=NT$${fmt.format(totals.second)})"
                    }
                    sb.appendLine("- Frequent / Repeated Daily Spend Hotspots (Latte Factor): $hotspotText")
                }
            }
        }

        // 6. 月收入（含多元固定收入、本月／年度不定期獎金）、雙指標負擔比與全帳淨結餘／儲蓄率
        val ip = snapshot.incomePortfolio
        val income = snapshot.effectiveMonthlyIncomeForBurden
        val charityMonthlyEq = cp.monthlyEquivalentRecurringTotal
        val charityPart = if (charityMonthlyEq > 0L) {
            ", CharityRecurringEq=NT$${fmt.format(charityMonthlyEq)}"
        } else {
            ""
        }
        if (ip.hasAnyIncome) {
            val bonusPolicy = if (ip.includeBonusInBurdenRatio) {
                "included in current month burden ratio"
            } else {
                "excluded from monthly burden ratio (fixed income only)"
            }
            val topCats = ip.categoryBreakdown.take(5).joinToString(", ") { entry ->
                val label = io.github.bojiunwang.dreambar.domain.model.IncomeCategory.displayLabel(
                    entry.category,
                    isEnglish = isEn
                )
                "$label=NT$${fmt.format(entry.totalAmount)}(${entry.recordCount})"
            }
            sb.appendLine(
                "Multi-Source Income Portfolio: fixedMonthlyTotal=NT$${fmt.format(ip.fixedMonthlyTotal)} " +
                    "(activeFixed=${ip.activeFixedCount}, pausedFixed=${ip.pausedFixedCount}), " +
                    "currentMonthBonus=NT$${fmt.format(ip.currentMonthBonusTotal)}, " +
                    "currentYearBonusYTD=NT$${fmt.format(ip.currentYearBonusTotal)}, " +
                    "effectiveMonthlyIncome=NT$${fmt.format(ip.effectiveMonthlyIncome)} " +
                    "(bonus policy: $bonusPolicy)." +
                    if (topCats.isNotEmpty()) " Top categories: $topCats." else ""
            )
        }
        if (income != null && income > 0L) {
            val fixedRatio = snapshot.monthlyBurdenRatioPercent ?: 0.0
            val totalRatioWithDaily = snapshot.totalBurdenRatioWithDailyPercent ?: fixedRatio
            val netSurplus = snapshot.estimatedMonthlyNetSurplus ?: (income - snapshot.totalMonthlyOutflowWithDaily)
            val savingsRate = snapshot.estimatedSavingsRatePercent ?: 0.0
            val instShare = if (snapshot.totalMonthlyOutflow > 0L) {
                (snapshot.installmentMonthlyDue.toDouble() / snapshot.totalMonthlyOutflow.toDouble() * 100.0).roundToInt()
            } else {
                0
            }
            val charityShare = if (snapshot.totalMonthlyOutflow > 0L && charityMonthlyEq > 0L) {
                (charityMonthlyEq.toDouble() / snapshot.totalMonthlyOutflow.toDouble() * 100.0).roundToInt()
            } else {
                0
            }
            val mortgageShare = (100 - instShare - charityShare).coerceAtLeast(0)
            val shareDetail = if (charityMonthlyEq > 0L) {
                "Installments=${instShare}%, DreamNest=${mortgageShare}%, Charity=${charityShare}%"
            } else {
                "Installments=${instShare}%, DreamNest=${100 - instShare}%"
            }
            val surplusFormatted = if (netSurplus >= 0L) {
                "NT$${fmt.format(netSurplus)}"
            } else {
                "-NT$${fmt.format(-netSurplus)} (DEFICIT)"
            }
            sb.appendLine(
                "Effective Monthly Income/Budget: NT$${fmt.format(income)} | " +
                    "Fixed Monthly Outflow (Installments + Dream Nest${if (charityMonthlyEq > 0L) " + Charity Recurring" else ""}): NT$${fmt.format(snapshot.totalMonthlyOutflow)} " +
                    "($shareDetail) | " +
                    "Fixed Burden Ratio: ${String.format(Locale.US, "%.1f", fixedRatio)}%"
            )
            sb.appendLine(
                "Total Monthly Outflow Including Daily Expenses: NT$${fmt.format(snapshot.totalMonthlyOutflowWithDaily)} " +
                    "(Fixed=NT$${fmt.format(snapshot.totalMonthlyOutflow)} + Daily=NT$${fmt.format(dp.monthDailyExpenseTotal)}) | " +
                    "Total Burden Ratio (with Daily): ${String.format(Locale.US, "%.1f", totalRatioWithDaily)}% | " +
                    "Est. Monthly Net Surplus: $surplusFormatted (Savings Rate: ${String.format(Locale.US, "%.1f", savingsRate)}%)"
            )
        } else {
            sb.appendLine(
                "Monthly Income/Budget: Not provided by user yet | " +
                    "Fixed Monthly Outflow: NT$${fmt.format(snapshot.totalMonthlyOutflow)} " +
                    "(Installments=NT$${fmt.format(snapshot.installmentMonthlyDue)}, DreamNest=NT$${fmt.format(mp.totalMonthlyPayment)}$charityPart)" +
                    if (dp.monthDailyExpenseTotal > 0L) {
                        " | Total Outflow Including Daily Expenses: NT$${fmt.format(snapshot.totalMonthlyOutflowWithDaily)} (Daily=NT$${fmt.format(dp.monthDailyExpenseTotal)})"
                    } else {
                        ""
                    }
            )
        }

        return sb.toString().trim()
    }

    /**
     * 計算今天與未來 5 天內的銀行結帳日、繳款日與房貸扣款日事件。
     */
    private fun buildBankCalendarEvents(
        snapshot: SpriteLedgerSnapshot,
        today: LocalDate,
        fmt: NumberFormat
    ): List<String> {
        val events = mutableListOf<Pair<Long, String>>()
        val activeByBank = snapshot.activeInstallments.groupBy { it.bankName.trim() }

        snapshot.bankSettings.forEach { bank ->
            val bankName = bank.bankName.trim()
            if (bankName.isEmpty()) return@forEach
            val items = activeByBank[bankName].orEmpty()
            val monthlyDue = items.sumOf { it.currentPeriodAmount }
            val remainingTotal = items.sumOf { it.remainingAmount }
            val debtSnippet = if (items.isNotEmpty()) {
                " (active=${items.size}, monthly=NT$${fmt.format(monthlyDue)}, remainingInstallmentDebt=NT$${fmt.format(remainingTotal)})"
            } else {
                " (no active installments)"
            }

            val daysToClosing = daysUntilNextMonthlyDay(today, bank.statementClosingDay)
            if (daysToClosing in 0L..5L) {
                val whenTag = if (daysToClosing == 0L) "TODAY" else "in $daysToClosing days"
                events += daysToClosing to "[$whenTag] $bankName STATEMENT CLOSING DAY (day ${bank.statementClosingDay})$debtSnippet"
            }

            val daysToDue = daysUntilNextMonthlyDay(today, bank.paymentDueDay)
            if (daysToDue in 0L..5L) {
                val whenTag = if (daysToDue == 0L) "TODAY" else "in $daysToDue days"
                events += daysToDue to "[$whenTag] $bankName PAYMENT DUE DAY (day ${bank.paymentDueDay})$debtSnippet"
            }
        }

        // 若某筆分期所屬銀行未設定 BankSetting，但該品項有個別 billingDay，同樣納入今日／近日提醒
        val configuredBankNames = snapshot.bankSettings.map { it.bankName.trim().lowercase() }.toSet()
        activeByBank
            .filterKeys { it.isNotEmpty() && it.lowercase() !in configuredBankNames }
            .forEach { (bankName, items) ->
                val billingDays = items.map { it.billingDay }.distinct()
                billingDays.forEach { day ->
                    val diff = daysUntilNextMonthlyDay(today, day)
                    if (diff in 0L..5L) {
                        val dayItems = items.filter { it.billingDay == day }
                        val whenTag = if (diff == 0L) "TODAY" else "in $diff days"
                        events += diff to "[$whenTag] $bankName BILLING DAY (day $day, ${dayItems.size} items, monthly=NT$${fmt.format(dayItems.sumOf { it.currentPeriodAmount })})"
                    }
                }
            }

        // 築巢房貸扣款日（尚未達撥款起始日者本月不扣款，不列入近期扣款提醒）
        snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff && !it.isNotStarted }
            .forEach { summary ->
                val loan = summary.loan
                val diff = daysUntilNextMonthlyDay(today, loan.paymentDay)
                if (diff in 0L..5L) {
                    val whenTag = if (diff == 0L) "TODAY" else "in $diff days"
                    events += diff to "[$whenTag] Dream Nest Mortgage '${loan.loanName}' (${loan.bankName}) PAYMENT DAY (day ${loan.paymentDay}, monthly=NT$${fmt.format(summary.effectiveCurrentMonthPayment)})"
                }
            }

        // 愛心公益常態定額捐款近日扣款（未來 5 天內）
        snapshot.charityPortfolio.items
            .filter { it.donation.isActiveRecurring }
            .forEach { computed ->
                val nextDate = computed.nextDeductionDate ?: return@forEach
                val diff = ChronoUnit.DAYS.between(today, nextDate)
                if (diff in 0L..5L) {
                    val whenTag = if (diff == 0L) "TODAY" else "in $diff days"
                    val d = computed.donation
                    val bankTag = d.bankName.trim().takeIf { it.isNotEmpty() }?.let { " via $it" }.orEmpty()
                    events += diff to "[$whenTag] Charity Recurring Donation '${d.organizationName}'$bankTag DEDUCTION DAY ($nextDate, amount=NT$${fmt.format(d.amount)})"
                }
            }

        return events
            .sortedBy { it.first }
            .map { it.second }
    }

    /**
     * 依銀行彙整：尚欠分期總金額、筆數、本月分期金額、日常信用卡一次付清刷卡歸戶、結帳日／繳款日與築巢房貸餘額。
     */
    private fun buildPerBankBreakdown(
        snapshot: SpriteLedgerSnapshot,
        fmt: NumberFormat
    ): List<String> {
        val settingByKey = snapshot.bankSettings.associateBy { it.bankName.trim().lowercase() }
        val activeByKey = snapshot.activeInstallments.groupBy { it.bankName.trim().lowercase() }
        val mortgageByKey = snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff }
            .groupBy { it.loan.bankName.trim().lowercase() }
        val dailyCardByKey = snapshot.dailyExpensePortfolio.creditCardBankTotals.entries
            .associate { (bankName, amount) ->
                bankName.trim().lowercase() to Triple(
                    bankName.trim(),
                    amount,
                    snapshot.dailyExpensePortfolio.creditCardBankCounts[bankName] ?: 0
                )
            }

        val allKeys = (settingByKey.keys + activeByKey.keys + mortgageByKey.keys + dailyCardByKey.keys)
            .filter { it.isNotEmpty() }
            .distinct()

        return allKeys.mapNotNull { key ->
            val setting = settingByKey[key]
            val instItems = activeByKey[key].orEmpty()
            val mortgages = mortgageByKey[key].orEmpty()
            val dailyCard = dailyCardByKey[key]
            if (setting == null && instItems.isEmpty() && mortgages.isEmpty() && dailyCard == null) {
                return@mapNotNull null
            }

            val displayName = setting?.bankName?.trim()
                ?: instItems.firstOrNull()?.bankName?.trim()
                ?: mortgages.firstOrNull()?.loan?.bankName?.trim()
                ?: dailyCard?.first
                ?: return@mapNotNull null

            val instRemaining = instItems.sumOf { it.remainingAmount }
            val instMonthly = instItems.sumOf { it.currentPeriodAmount }
            val mortgageRemaining = mortgages.sumOf { it.remainingPrincipal }
            val mortgageMonthly = mortgages.sumOf { it.effectiveCurrentMonthPayment }
            val dailyCardSpend = dailyCard?.second ?: 0L
            val dailyCardCount = dailyCard?.third ?: 0

            val parts = mutableListOf<String>()
            if (setting != null) {
                parts += "closingDay=${setting.statementClosingDay}, dueDay=${setting.paymentDueDay}"
            }
            if (instItems.isNotEmpty()) {
                parts += "owedInstallments=NT$${fmt.format(instRemaining)} (${instItems.size} active, monthly=NT$${fmt.format(instMonthly)})"
            } else {
                parts += "owedInstallments=NT$0"
            }
            if (dailyCardSpend > 0L) {
                val estCardBill = instMonthly + dailyCardSpend
                parts += "dailyCardSpend=NT$${fmt.format(dailyCardSpend)} ($dailyCardCount items), estCardMonthlyBill=NT$${fmt.format(estCardBill)}"
            }
            if (mortgages.isNotEmpty()) {
                parts += "mortgageRemaining=NT$${fmt.format(mortgageRemaining)} (monthly=NT$${fmt.format(mortgageMonthly)})"
            }
            val sortScore = instRemaining + instMonthly * 10L + dailyCardSpend * 10L + mortgageMonthly
            sortScore to "$displayName: ${parts.joinToString(" | ")}"
        }
            .sortedByDescending { it.first }
            .take(10)
            .map { it.second }
    }

    /**
     * 計算從今天起到下一次「每月第 targetDay 日」相距幾天（0 代表就是今天）。
     * 自動處理 2 月／小月天數上限（例如 31 日於 2 月視為當月最後一天）。
     */
    internal fun daysUntilNextMonthlyDay(today: LocalDate, targetDay: Int): Long {
        val clampedDay = targetDay.coerceIn(1, 31)
        val thisMonthDate = today.withDayOfMonth(clampedDay.coerceAtMost(today.lengthOfMonth()))
        val nextOccurrence = if (!thisMonthDate.isBefore(today)) {
            thisMonthDate
        } else {
            val nextYm = YearMonth.from(today).plusMonths(1)
            nextYm.atDay(clampedDay.coerceAtMost(nextYm.lengthOfMonth()))
        }
        return ChronoUnit.DAYS.between(today, nextOccurrence)
    }
}
