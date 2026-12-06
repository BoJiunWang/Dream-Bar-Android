package io.github.bojiunwang.dreamprogress.domain.engine

import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentCategory
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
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
 * 2. 完整匯出／還原首期金額（`firstPeriodAmount`）與年利率（`interestRate`），並於批次貼上時
 *    使用 `InstallmentCalculator` 自動精確拆分首期餘數。
 */
data class LedgerBackupPayload(
    val installments: List<InstallmentItem>,
    val bankSettings: List<BankSetting>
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
     * 匯出完整 JSON 備份（含分期紀錄、首期金額、利率與銀行設定）。
     */
    fun toJsonBackup(items: List<InstallmentItem>, bankSettings: List<BankSetting>): String {
        val root = JSONObject()
        root.put("version", 2)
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

        return root.toString(2)
    }

    /**
     * 還原 JSON 備份（向下相容 v1 無 firstPeriodAmount/interestRate 備份與純陣列格式）。
     */
    fun parseJsonBackup(rawJson: String): Result<LedgerBackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        val now = System.currentTimeMillis()
        val todayStr = LocalDate.now().format(ISO_DATE_FMT)

        val installments = mutableListOf<InstallmentItem>()
        val bankSettings = mutableListOf<BankSetting>()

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
        }

        LedgerBackupPayload(installments = installments, bankSettings = bankSettings)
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
     * 產生標準 RFC 5545 `.ics` 行事曆事件檔（依各分期剩餘期數建立每月扣款日 09:00 提醒事件）。
     */
    fun toIcsCalendar(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        today: LocalDate = LocalDate.now()
    ): String {
        val bankMap = bankSettings.associateBy { it.bankName.trim() }
        val dtStamp = ICS_STAMP_FMT.format(Instant.now())
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//DreamProgress//Android//ZH-TW")
        sb.appendLine("CALSCALE:GREGORIAN")

        items.filter { !it.isPaidOff }.forEach { item ->
            val dueDay = bankMap[item.bankName.trim()]?.paymentDueDay ?: item.billingDay
            var startDate = today.withDayOfMonth(dueDay.coerceAtMost(today.lengthOfMonth()))
            if (startDate.isBefore(today)) {
                val nextMonth = today.plusMonths(1)
                startDate = nextMonth.withDayOfMonth(dueDay.coerceAtMost(nextMonth.lengthOfMonth()))
            }
            val dateStr = startDate.format(ICS_DATE_FMT)
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${item.id}@dream-progress.app")
            sb.appendLine("DTSTAMP:$dtStamp")
            sb.appendLine("DTSTART:${dateStr}T090000")
            sb.appendLine("DTEND:${dateStr}T093000")
            sb.appendLine("RRULE:FREQ=MONTHLY;COUNT=${item.remainingPeriods.coerceAtLeast(1)}")
            sb.appendLine("SUMMARY:[分期繳款] ${item.bankName} - ${item.itemName} (NT$${item.currentPeriodAmount})")
            sb.appendLine("DESCRIPTION:銀行：${item.bankName}\\n項目：${item.itemName}\\n本期金額：NT$${item.currentPeriodAmount}\\n剩餘期數：${item.remainingPeriods}/${item.totalPeriods}")
            sb.appendLine("BEGIN:VALARM")
            sb.appendLine("TRIGGER:-P1D")
            sb.appendLine("ACTION:DISPLAY")
            sb.appendLine("DESCRIPTION:明日為 ${item.bankName} 分期扣款日")
            sb.appendLine("END:VALARM")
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
