package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：Domain / 資料匯出與批次匯入轉換引擎（java.time 現代化版本）
 * 套用模式：Adapter / Codec Pattern
 *
 * 為什麼這樣設計（Why）：
 * 1. 全面改用 `java.time`（`LocalDate`、`LocalDateTime`、`Instant`、`DateTimeFormatter`）。
 * 2. 完整匯出／還原首期金額（`firstPeriodAmount`）、年利率（`interestRate`）與築巢房貸（`mortgages`），
 *    並保持完全向下相容舊版僅含 `installments` 之 JSON 備份檔。
 */
data class LedgerBackupPayload(
    val installments: List<InstallmentItem>,
    val bankSettings: List<BankSetting>,
    val mortgages: List<MortgageLoan> = emptyList(),
    val charityDonations: List<CharityDonation> = emptyList(),
    val incomeRecords: List<IncomeRecord> = emptyList(),
    val customIncomeCategories: List<String> = emptyList()
)

object ExportImportCodec {

    private val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val ISO_DATETIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    private val ICS_STAMP_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.US).withZone(ZoneOffset.UTC)
    private val ICS_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    /**
     * 產生可一鍵貼入 Google Sheets 的 TSV 文字（支援純數值或動態公式模式）。
     */
    fun toTsv(items: List<InstallmentItem>, includeFormulas: Boolean): String {
        val sb = StringBuilder()
        sb.appendLine("項目名稱\t銀行\t分類\t總金額\t總期數\t剩餘期數\t首期金額\t每期金額\t年利率(%)\t剩餘餘額\t帳單日\t購買日期\t備註")
        items.forEachIndexed { idx, item ->
            val rowNum = idx + 2
            val amountPerPeriodCell = if (includeFormulas && !item.hasInterest) {
                "=IF(E$rowNum>0,INT(D$rowNum/E$rowNum),0)"
            } else {
                item.amountPerPeriod.toString()
            }
            val firstPeriodCell = if (includeFormulas && !item.hasInterest) {
                "=IF(E$rowNum>0,INT(D$rowNum/E$rowNum)+MOD(D$rowNum,E$rowNum),0)"
            } else {
                item.effectiveFirstPeriodAmount.toString()
            }
            val remainingAmountCell = if (includeFormulas && !item.hasInterest) {
                "=IF(F$rowNum=E$rowNum,G$rowNum+H$rowNum*(F$rowNum-1),F$rowNum*H$rowNum)"
            } else {
                item.remainingAmount.toString()
            }
            sb.appendLine(
                listOf(
                    sanitizeCell(item.itemName),
                    sanitizeCell(item.bankName),
                    sanitizeCell(InstallmentCategory.displayLabel(item.category, isEnglish = false)),
                    item.totalAmount.toString(),
                    item.totalPeriods.toString(),
                    item.remainingPeriods.toString(),
                    firstPeriodCell,
                    amountPerPeriodCell,
                    formatRate(item.interestRate),
                    remainingAmountCell,
                    item.billingDay.toString(),
                    item.purchaseDate,
                    sanitizeCell(item.notes)
                ).joinToString("\t")
            )
        }
        return sb.toString()
    }

    /**
     * 產生帶 UTF-8 BOM 的 CSV 內容，確保 Excel 與 Google Sheets 開啟繁體中文不亂碼。
     */
    fun toCsvUtf8(items: List<InstallmentItem>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("項目名稱,銀行,分類,總金額,總期數,剩餘期數,首期金額,每期金額,年利率(%),剩餘餘額,帳單日,購買日期,備註")
        for (item in items) {
            val cols = listOf(
                escapeCsv(item.itemName),
                escapeCsv(item.bankName),
                escapeCsv(InstallmentCategory.displayLabel(item.category, isEnglish = false)),
                item.totalAmount.toString(),
                item.totalPeriods.toString(),
                item.remainingPeriods.toString(),
                item.effectiveFirstPeriodAmount.toString(),
                item.amountPerPeriod.toString(),
                formatRate(item.interestRate),
                item.remainingAmount.toString(),
                item.billingDay.toString(),
                escapeCsv(item.purchaseDate),
                escapeCsv(item.notes)
            )
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    /**
     * 匯出完整 JSON 備份（v5：含分期紀錄、築巢房貸、愛心捐款、多元收入來源、自訂收入類別與銀行設定）。
     */
    fun toJsonBackup(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        mortgages: List<MortgageLoan> = emptyList(),
        charityDonations: List<CharityDonation> = emptyList(),
        incomeRecords: List<IncomeRecord> = emptyList(),
        customIncomeCategories: List<String> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("version", 5)
        root.put("exportedAt", LocalDateTime.now().format(ISO_DATETIME_FMT))

        val instArray = JSONArray()
        items.forEach { item ->
            instArray.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("itemName", item.itemName)
                    put("bankName", item.bankName)
                    put("totalAmount", item.totalAmount)
                    put("totalPeriods", item.totalPeriods)
                    put("remainingPeriods", item.remainingPeriods)
                    put("amountPerPeriod", item.amountPerPeriod)
                    put("firstPeriodAmount", item.effectiveFirstPeriodAmount)
                    put("interestRate", item.interestRate)
                    put("billingDay", item.billingDay)
                    put("purchaseDate", item.purchaseDate)
                    put("category", InstallmentCategory.normalizeForStorage(item.category))
                    put("notes", item.notes)
                    put("reminderEnabled", item.reminderEnabled)
                    if (item.lastAutoSettledCycle != null) {
                        put("lastAutoSettledCycle", item.lastAutoSettledCycle)
                    }
                }
            )
        }
        root.put("installments", instArray)

        val bankArray = JSONArray()
        bankSettings.forEach { bank ->
            bankArray.put(
                JSONObject().apply {
                    put("id", bank.id)
                    put("bankName", bank.bankName)
                    put("statementClosingDay", bank.statementClosingDay)
                    put("paymentDueDay", bank.paymentDueDay)
                }
            )
        }
        root.put("bankSettings", bankArray)

        val mortgageArray = JSONArray()
        mortgages.forEach { loan ->
            mortgageArray.put(
                JSONObject().apply {
                    put("id", loan.id)
                    put("loanName", loan.loanName)
                    put("bankName", loan.bankName)
                    put("principalAmount", loan.principalAmount)
                    put("totalMonths", loan.totalMonths)
                    put("gracePeriodMonths", loan.gracePeriodMonths)
                    put("repaymentMethod", loan.repaymentMethod.name)
                    put("startDate", loan.startDate)
                    put("paymentDay", loan.paymentDay)
                    put("initialAnnualRate", loan.initialAnnualRate)
                    put("rateSegmentsJson", MortgageJsonCodec.encodeRateSegments(loan.rateSegments))
                    put("prepaymentsJson", MortgageJsonCodec.encodePrepayments(loan.prepayments))
                    put("paymentOverridesJson", MortgageJsonCodec.encodePaymentOverrides(loan.paymentOverrides))
                    if (loan.bankActualMonthlyPayment != null) {
                        put("bankActualMonthlyPayment", loan.bankActualMonthlyPayment)
                    }
                    put("notes", loan.notes)
                    put("reminderEnabled", loan.reminderEnabled)
                }
            )
        }
        root.put("mortgages", mortgageArray)

        val charityArray = JSONArray()
        charityDonations.forEach { donation ->
            charityArray.put(
                JSONObject().apply {
                    put("id", donation.id)
                    put("organizationName", donation.organizationName)
                    put("kind", donation.kind.name)
                    put("frequency", donation.frequency.name)
                    put("amount", donation.amount)
                    put("startDate", donation.startDate)
                    put("deductionDay", donation.deductionDay)
                    put("paymentMethod", donation.paymentMethod.name)
                    put("bankName", donation.bankName)
                    put("status", donation.status.name)
                    if (!donation.pausedSince.isNullOrBlank()) {
                        put("pausedSince", donation.pausedSince)
                    }
                    put("amountHistoryJson", CharityDonationJsonCodec.encodeAmountHistory(donation.amountHistory))
                    put("pauseIntervalsJson", CharityDonationJsonCodec.encodePauseIntervals(donation.pauseIntervals))
                    put(
                        "customMonthsJson",
                        if (donation.isRecurring && donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
                            CharityDonationJsonCodec.encodeCustomMonths(donation.customMonths)
                        } else {
                            "[]"
                        }
                    )
                    put("reminderEnabled", donation.reminderEnabled)
                    put("notes", donation.notes)
                }
            )
        }
        root.put("charityDonations", charityArray)

        val incomeArray = JSONArray()
        incomeRecords.forEach { income ->
            incomeArray.put(
                JSONObject().apply {
                    put("id", income.id)
                    put("title", income.title)
                    put("category", IncomeCategory.normalizeForStorage(income.category))
                    put("kind", income.kind.name)
                    put("amount", income.amount)
                    put("receivedDate", income.receivedDate)
                    put("active", income.active)
                    put("notes", income.notes)
                }
            )
        }
        root.put("incomeRecords", incomeArray)

        val customIncomeCatArray = JSONArray()
        customIncomeCategories
            .map { it.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && IncomeCategory.isCustom(it) }
            .distinctBy { it.lowercase() }
            .forEach { customIncomeCatArray.put(it) }
        root.put("customIncomeCategories", customIncomeCatArray)

        return root.toString(2)
    }

    /**
     * 還原 JSON 備份（向下相容 v1~v4 備份與純陣列格式）。
     */
    fun parseJsonBackup(rawJson: String): Result<LedgerBackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        val now = System.currentTimeMillis()
        val todayStr = LocalDate.now().format(ISO_DATE_FMT)

        val installments = mutableListOf<InstallmentItem>()
        val bankSettings = mutableListOf<BankSetting>()
        val mortgages = mutableListOf<MortgageLoan>()
        val charityDonations = mutableListOf<CharityDonation>()
        val incomeRecords = mutableListOf<IncomeRecord>()
        val customIncomeCategories = mutableListOf<String>()

        fun parseInstallmentArray(arr: JSONArray) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("itemName", "").trim()
                val bank = obj.optString("bankName", "").trim()
                if (name.isEmpty() || bank.isEmpty()) continue
                val totalAmount = obj.optLong("totalAmount", 0L).coerceAtLeast(1L)
                val totalPeriods = obj.optInt("totalPeriods", 1).coerceIn(1, 360)
                val remaining = obj.optInt("remainingPeriods", totalPeriods).coerceIn(0, totalPeriods)
                val interestRate = obj.optDouble("interestRate", 0.0)
                    .let { if (it.isNaN() || it.isInfinite()) 0.0 else it.coerceIn(0.0, 100.0) }
                val fallbackSchedule = InstallmentCalculator.calculate(totalAmount, totalPeriods, interestRate)
                val perPeriod = if (obj.has("amountPerPeriod")) {
                    obj.optLong("amountPerPeriod", fallbackSchedule.regularPeriodAmount).coerceAtLeast(0L)
                } else {
                    fallbackSchedule.regularPeriodAmount
                }
                val firstPeriod = if (obj.has("firstPeriodAmount")) {
                    obj.optLong("firstPeriodAmount", perPeriod).coerceAtLeast(0L)
                } else {
                    if (perPeriod == fallbackSchedule.regularPeriodAmount) {
                        fallbackSchedule.firstPeriodAmount
                    } else {
                        perPeriod
                    }
                }
                val billingDay = obj.optInt("billingDay", 15).coerceIn(1, 31)
                val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    ?: "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                installments.add(
                    InstallmentItem(
                        id = id,
                        itemName = name.take(120),
                        bankName = bank.take(60),
                        totalAmount = totalAmount,
                        totalPeriods = totalPeriods,
                        remainingPeriods = remaining,
                        amountPerPeriod = perPeriod,
                        firstPeriodAmount = firstPeriod,
                        interestRate = interestRate,
                        billingDay = billingDay,
                        purchaseDate = obj.optString("purchaseDate", todayStr).ifBlank { todayStr }.take(20),
                        category = InstallmentCategory.normalizeForStorage(obj.optString("category", "OTHER")),
                        notes = obj.optString("notes", "").take(500),
                        reminderEnabled = obj.optBoolean("reminderEnabled", true),
                        lastAutoSettledCycle = obj.optString("lastAutoSettledCycle", "").ifBlank { null },
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }

        if (trimmed.startsWith("[")) {
            parseInstallmentArray(JSONArray(trimmed))
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("installments")?.let { parseInstallmentArray(it) }
            root.optJSONArray("bankSettings")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val bankName = obj.optString("bankName", "").trim()
                    if (bankName.isEmpty()) continue
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "bank_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    bankSettings.add(
                        BankSetting(
                            id = id,
                            bankName = bankName.take(60),
                            statementClosingDay = obj.optInt("statementClosingDay", 15).coerceIn(1, 31),
                            paymentDueDay = obj.optInt("paymentDueDay", 28).coerceIn(1, 31),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("mortgages")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val loanName = obj.optString("loanName", "").trim()
                    val bankName = obj.optString("bankName", "").trim()
                    if (loanName.isEmpty() || bankName.isEmpty()) continue
                    val totalMonths = obj.optInt("totalMonths", 360)
                        .coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
                    val graceMonths = obj.optInt("gracePeriodMonths", 0)
                        .coerceIn(0, (totalMonths - 1).coerceAtLeast(0))
                    val method = MortgageRepaymentMethod.entries.firstOrNull {
                        it.name == obj.optString("repaymentMethod", MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT.name)
                    } ?: MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "mort_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    val bankActual = if (obj.has("bankActualMonthlyPayment") && !obj.isNull("bankActualMonthlyPayment")) {
                        obj.optLong("bankActualMonthlyPayment", 0L).takeIf { it > 0L }
                    } else {
                        null
                    }
                    mortgages.add(
                        MortgageLoan(
                            id = id,
                            loanName = loanName.take(120),
                            bankName = bankName.take(60),
                            principalAmount = obj.optLong("principalAmount", 1_000_000L)
                                .coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
                            totalMonths = totalMonths,
                            gracePeriodMonths = graceMonths,
                            repaymentMethod = method,
                            startDate = obj.optString("startDate", todayStr).ifBlank { todayStr }.take(20),
                            paymentDay = obj.optInt("paymentDay", 15).coerceIn(1, 31),
                            initialAnnualRate = obj.optDouble("initialAnnualRate", 2.0)
                                .let { if (it.isNaN() || it.isInfinite()) 2.0 else it.coerceIn(0.0, 30.0) },
                            rateSegments = MortgageJsonCodec.decodeRateSegments(obj.optString("rateSegmentsJson", "[]")),
                            prepayments = MortgageJsonCodec.decodePrepayments(obj.optString("prepaymentsJson", "[]")),
                            paymentOverrides = MortgageJsonCodec.decodePaymentOverrides(obj.optString("paymentOverridesJson", "[]")),
                            bankActualMonthlyPayment = bankActual,
                            notes = obj.optString("notes", "").take(500),
                            reminderEnabled = obj.optBoolean("reminderEnabled", true),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("charityDonations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val orgName = obj.optString("organizationName", "").trim()
                    if (orgName.isEmpty()) continue
                    val kind = CharityDonationKind.entries.firstOrNull {
                        it.name == obj.optString("kind", CharityDonationKind.RECURRING.name)
                    } ?: CharityDonationKind.RECURRING
                    val parsedFreq = CharityDonationFrequency.entries.firstOrNull {
                        it.name == obj.optString("frequency", CharityDonationFrequency.MONTHLY.name)
                    } ?: if (kind == CharityDonationKind.ONE_TIME) {
                        CharityDonationFrequency.ONE_TIME
                    } else {
                        CharityDonationFrequency.MONTHLY
                    }
                    val paymentMethod = CharityPaymentMethod.entries.firstOrNull {
                        it.name == obj.optString("paymentMethod", CharityPaymentMethod.CREDIT_CARD.name)
                    } ?: CharityPaymentMethod.CREDIT_CARD
                    val parsedStatus = CharityDonationStatus.entries.firstOrNull {
                        it.name == obj.optString("status", CharityDonationStatus.ACTIVE.name)
                    } ?: if (kind == CharityDonationKind.ONE_TIME) {
                        CharityDonationStatus.COMPLETED
                    } else {
                        CharityDonationStatus.ACTIVE
                    }
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "char_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    charityDonations.add(
                        CharityDonation(
                            id = id,
                            organizationName = orgName.take(120),
                            kind = kind,
                            frequency = if (kind == CharityDonationKind.ONE_TIME) {
                                CharityDonationFrequency.ONE_TIME
                            } else if (parsedFreq == CharityDonationFrequency.ONE_TIME) {
                                CharityDonationFrequency.MONTHLY
                            } else {
                                parsedFreq
                            },
                            amount = obj.optLong("amount", 500L).coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
                            startDate = obj.optString("startDate", todayStr).ifBlank { todayStr }.take(20),
                            deductionDay = obj.optInt("deductionDay", 15).coerceIn(1, 31),
                            paymentMethod = paymentMethod,
                            bankName = obj.optString("bankName", "").trim().take(60),
                            status = if (kind == CharityDonationKind.ONE_TIME) {
                                CharityDonationStatus.COMPLETED
                            } else if (parsedStatus == CharityDonationStatus.COMPLETED) {
                                CharityDonationStatus.ACTIVE
                            } else {
                                parsedStatus
                            },
                            pausedSince = obj.optString("pausedSince", "").trim().take(20).ifEmpty { null },
                            amountHistory = CharityDonationJsonCodec.decodeAmountHistory(obj.optString("amountHistoryJson", "[]")),
                            pauseIntervals = CharityDonationJsonCodec.decodePauseIntervals(obj.optString("pauseIntervalsJson", "[]")),
                            customMonths = if (kind == CharityDonationKind.RECURRING && parsedFreq == CharityDonationFrequency.CUSTOM_MONTHS) {
                                CharityDonationJsonCodec.decodeCustomMonths(obj.optString("customMonthsJson", "[]"))
                            } else {
                                emptyList()
                            },
                            reminderEnabled = obj.optBoolean("reminderEnabled", true),
                            notes = obj.optString("notes", "").take(500),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("incomeRecords")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val amount = obj.optLong("amount", 0L)
                    if (amount <= 0L) continue
                    val normalizedCategory = IncomeCategory.normalizeForStorage(
                        obj.optString("category", IncomeCategory.OTHER.name)
                    )
                    val title = obj.optString("title", "").trim().take(120)
                        .ifEmpty { IncomeCategory.displayLabel(normalizedCategory, isEnglish = false) }
                    val kind = IncomeKind.entries.firstOrNull {
                        it.name == obj.optString("kind", IncomeKind.FIXED_MONTHLY.name)
                    } ?: IncomeKind.FIXED_MONTHLY
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "inc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    incomeRecords.add(
                        IncomeRecord(
                            id = id,
                            title = title,
                            category = normalizedCategory,
                            kind = kind,
                            amount = amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
                            receivedDate = obj.optString("receivedDate", todayStr).ifBlank { todayStr }.take(20),
                            active = obj.optBoolean("active", true),
                            notes = obj.optString("notes", "").take(500),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("customIncomeCategories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val cat = arr.optString(i, "").trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
                    if (cat.isNotEmpty() && IncomeCategory.isCustom(cat)) {
                        customIncomeCategories.add(cat)
                    }
                }
            }
        }

        LedgerBackupPayload(
            installments = installments,
            bankSettings = bankSettings,
            mortgages = mortgages,
            charityDonations = charityDonations,
            incomeRecords = incomeRecords,
            customIncomeCategories = customIncomeCategories.distinctBy { it.lowercase() }
        )
    }

    /**
     * 解析使用者從試算表多列貼上之 TSV 或 CSV 批次匯入資料，並自動計算首期與其餘各期金額。
     */
    fun parseBatchPaste(rawText: String): List<InstallmentItem> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val todayStr = LocalDate.now().format(ISO_DATE_FMT)

        val results = mutableListOf<InstallmentItem>()
        for (line in lines) {
            val cols = if (line.contains("\t")) line.split("\t") else line.split(",")
            if (cols.size < 4) continue
            val first = cols[0].trim().removeSurrounding("\"")
            if (first.equals("項目名稱", true) || first.equals("itemName", true) || first.equals("項目", true)) {
                continue
            }
            val bank = cols[1].trim().removeSurrounding("\"")
            if (first.isBlank() || bank.isBlank()) continue

            val col2Num = cols[2].replace(Regex("[^0-9]"), "").toLongOrNull()
            val parsedRow = if (col2Num == null && cols.size >= 6) {
                val cat = InstallmentCategory.normalizeForStorage(cols[2].removeSurrounding("\""))
                val amt = cols[3].replace(Regex("[^0-9]"), "").toLongOrNull() ?: continue
                val totP = cols[4].replace(Regex("[^0-9]"), "").toIntOrNull()?.coerceIn(1, 360) ?: 1
                val remP = cols[5].replace(Regex("[^0-9]"), "").toIntOrNull()?.coerceIn(0, totP) ?: totP
                val bDay = cols.getOrNull(10)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(1, 31)
                    ?: cols.getOrNull(8)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(1, 31)
                    ?: 15
                val noteStr = cols.getOrNull(12)?.trim()?.removeSurrounding("\"")
                    ?: cols.getOrNull(10)?.trim()?.removeSurrounding("\"")
                    ?: ""
                ParsedBatchRow(cat, amt, totP, remP, bDay, noteStr)
            } else {
                val amt = col2Num ?: continue
                val totP = cols[3].replace(Regex("[^0-9]"), "").toIntOrNull()?.coerceIn(1, 360) ?: 1
                val remP = cols.getOrNull(4)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(0, totP) ?: totP
                val bDay = cols.getOrNull(5)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(1, 31) ?: 15
                val cat = InstallmentCategory.normalizeForStorage(cols.getOrNull(6)?.removeSurrounding("\""))
                val noteStr = cols.getOrNull(7)?.trim()?.removeSurrounding("\"") ?: ""
                ParsedBatchRow(cat, amt, totP, remP, bDay, noteStr)
            }

            val safeAmount = parsedRow.totalAmount.coerceAtLeast(1L)
            val schedule = InstallmentCalculator.calculate(safeAmount, parsedRow.totalPeriods, 0.0)

            results.add(
                InstallmentItem(
                    id = "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    itemName = first.take(120),
                    bankName = bank.take(60),
                    totalAmount = safeAmount,
                    totalPeriods = parsedRow.totalPeriods,
                    remainingPeriods = parsedRow.remainingPeriods,
                    amountPerPeriod = schedule.regularPeriodAmount,
                    firstPeriodAmount = schedule.firstPeriodAmount,
                    interestRate = 0.0,
                    billingDay = parsedRow.billingDay,
                    purchaseDate = todayStr,
                    category = parsedRow.category,
                    notes = parsedRow.notes.take(500),
                    reminderEnabled = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        return results
    }

    /**
     * 產生標準 RFC 5545 `.ics` 行事曆事件檔（依各分期剩餘期數建立每月繳款日 09:00 提醒事件）。
     *
     * 同步依工具箱所選的 [reminderLeadDays] 輸出對應的 `VALARM`（`-P3D` / `-P1D` / `PT0S`），
     * 確保行事曆提醒與 App 本機通知節奏完全一致。
     */
    fun toIcsCalendar(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        today: LocalDate = LocalDate.now(),
        reminderLeadDays: Set<ReminderLeadDay> = ReminderLeadDay.DEFAULT_SET,
        charityDonations: List<CharityDonation> = emptyList()
    ): String {
        val bankMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim().lowercase() }
        val orderedLeadDays = ReminderLeadDay.ordered(
            reminderLeadDays.ifEmpty { ReminderLeadDay.DEFAULT_SET }
        )
        val dtStamp = ICS_STAMP_FMT.format(Instant.now())
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//DreamBar//Android//ZH-TW")
        sb.appendLine("CALSCALE:GREGORIAN")

        items.filter { !it.isPaidOff }.forEach { item ->
            val dueDay = bankMap[item.bankName.trim().lowercase()]?.paymentDueDay ?: item.billingDay
            val startDate = ReminderScheduleEngine.nextDueDate(today, dueDay)
            val dateStr = startDate.format(ICS_DATE_FMT)
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${item.id}@dream-bar.app")
            sb.appendLine("DTSTAMP:$dtStamp")
            sb.appendLine("DTSTART:${dateStr}T090000")
            sb.appendLine("DTEND:${dateStr}T093000")
            sb.appendLine("RRULE:FREQ=MONTHLY;COUNT=${item.remainingPeriods.coerceAtLeast(1)}")
            sb.appendLine("SUMMARY:[圓夢進度] ${item.bankName} - ${item.itemName} (NT$${item.currentPeriodAmount})")
            sb.appendLine("DESCRIPTION:銀行：${item.bankName}\\n夢想項目：${item.itemName}\\n本期夢想投入：NT$${item.currentPeriodAmount}\\n尚餘期數：${item.remainingPeriods}/${item.totalPeriods}")
            orderedLeadDays.forEach { leadDay ->
                val alarmDescription = when (leadDay) {
                    ReminderLeadDay.THREE_DAYS_BEFORE -> "3 天後為 ${item.bankName} 圓夢推進日"
                    ReminderLeadDay.ONE_DAY_BEFORE -> "明日為 ${item.bankName} 圓夢推進日"
                    ReminderLeadDay.ON_DUE_DAY -> "今日為 ${item.bankName} 圓夢推進日"
                }
                sb.appendLine("BEGIN:VALARM")
                sb.appendLine("TRIGGER:${leadDay.icsTrigger}")
                sb.appendLine("ACTION:DISPLAY")
                sb.appendLine("DESCRIPTION:$alarmDescription")
                sb.appendLine("END:VALARM")
            }
            sb.appendLine("END:VEVENT")
        }

        // 常態進行中愛心公益捐款同步匯出至行事曆（依每月／每季／每年／自訂月份設定 RRULE 與對應 VALARM，信用卡自動對齊銀行扣款日）
        charityDonations
            .filter { it.isActiveRecurring && it.reminderEnabled }
            .forEach { rawDonation ->
                val donation = CharityDonationEngine.applyBankCreditCardDueDay(rawDonation, bankSettings)
                val nextDate = CharityDonationEngine.nextDeductionDate(donation, today) ?: return@forEach
                val dateStr = nextDate.format(ICS_DATE_FMT)
                val rrule = when (donation.frequency) {
                    CharityDonationFrequency.MONTHLY -> "FREQ=MONTHLY"
                    CharityDonationFrequency.QUARTERLY -> "FREQ=MONTHLY;INTERVAL=3"
                    CharityDonationFrequency.YEARLY -> "FREQ=YEARLY"
                    CharityDonationFrequency.CUSTOM_MONTHS -> {
                        val months = CharityDonationEngine.effectiveCustomMonths(donation, nextDate.monthValue)
                        "FREQ=YEARLY;BYMONTH=${months.joinToString(",")}"
                    }
                    CharityDonationFrequency.ONE_TIME -> return@forEach
                }
                val dueAmount = CharityDonationEngine.amountForMonth(
                    donation,
                    java.time.YearMonth.from(nextDate)
                )
                val bankSuffix = donation.bankName.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
                val scheduleDesc = if (donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
                    val monthsLabel = CharityDonationEngine.formatCustomMonthsSummary(
                        CharityDonationEngine.effectiveCustomMonths(donation, nextDate.monthValue),
                        isEnglish = false
                    )
                    "$monthsLabel ${donation.deductionDay} 日"
                } else {
                    "每月/期 ${donation.deductionDay} 日"
                }
                sb.appendLine("BEGIN:VEVENT")
                sb.appendLine("UID:charity-${donation.id}@dream-bar.app")
                sb.appendLine("DTSTAMP:$dtStamp")
                sb.appendLine("DTSTART:${dateStr}T090000")
                sb.appendLine("DTEND:${dateStr}T093000")
                sb.appendLine("RRULE:$rrule")
                sb.appendLine("SUMMARY:[愛心捐款] ${donation.organizationName}$bankSuffix (NT$$dueAmount)")
                sb.appendLine("DESCRIPTION:受贈機構：${donation.organizationName}\\n定額金額：NT$$dueAmount\\n扣款日：$scheduleDesc")
                orderedLeadDays.forEach { leadDay ->
                    val alarmDescription = when (leadDay) {
                        ReminderLeadDay.THREE_DAYS_BEFORE -> "3 天後為 ${donation.organizationName} 愛心捐款扣款日"
                        ReminderLeadDay.ONE_DAY_BEFORE -> "明日為 ${donation.organizationName} 愛心捐款扣款日"
                        ReminderLeadDay.ON_DUE_DAY -> "今日為 ${donation.organizationName} 愛心捐款扣款日"
                    }
                    sb.appendLine("BEGIN:VALARM")
                    sb.appendLine("TRIGGER:${leadDay.icsTrigger}")
                    sb.appendLine("ACTION:DISPLAY")
                    sb.appendLine("DESCRIPTION:$alarmDescription")
                    sb.appendLine("END:VALARM")
                }
                sb.appendLine("END:VEVENT")
            }

        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun formatRate(rate: Double): String =
        if (rate <= 0.0001) "0" else String.format(Locale.US, "%.2f", rate).trimEnd('0').trimEnd('.')

    private data class ParsedBatchRow(
        val category: String,
        val totalAmount: Long,
        val totalPeriods: Int,
        val remainingPeriods: Int,
        val billingDay: Int,
        val notes: String
    )

    private fun sanitizeCell(value: String): String =
        value.replace("\t", " ").replace("\n", " ").replace("\r", " ")

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\"", "\"\"")
        return if (cleaned.contains(",") || cleaned.contains("\n") || cleaned.contains("\"")) {
            "\"$cleaned\""
        } else {
            cleaned
        }
    }
}
