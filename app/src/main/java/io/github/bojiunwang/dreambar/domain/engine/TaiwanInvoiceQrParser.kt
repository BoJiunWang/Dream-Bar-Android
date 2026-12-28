package io.github.bojiunwang.dreambar.domain.engine

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 檔案層級：Domain / 台灣電子發票證明聯 QR Code 解析引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Parser / Value Object Pattern
 *
 * 為什麼這樣設計（Why）：
 * 台灣財政部電子發票證明聯左方 QR Code 遵循固定 77 碼標準結構（字軌 10 碼 + 民國日期 7 碼 +
 * 隨機碼 4 碼 + 銷售額 Hex 8 碼 + 總計金額 Hex 8 碼 + 買方統編 8 碼 + 賣方統編 8 碼 + 加密資訊 24 碼），
 * 其後可接 `:` 分隔的消費品項明細（品名:數量:單價）。
 * 將解析與防呆獨立為純 Kotlin 引擎，讓 Google Code Scanner 回傳字串後即可立即自動帶入日期、金額、
 * 發票號碼與品項摘要，同時可於 JVM 單元測試完整覆蓋閏年、十六進位金額與右側 QR 誤掃情境。
 */
@Immutable
data class TaiwanInvoiceItem(
    val name: String,
    val quantity: Int,
    val unitPrice: Long
)

@Immutable
data class TaiwanInvoiceData(
    val invoiceNumber: String,
    val dateIso: String,
    val totalAmount: Long,
    val salesAmount: Long,
    val sellerBan: String,
    val buyerBan: String,
    val items: List<TaiwanInvoiceItem> = emptyList()
) {
    /** 依發票明細自動建議記帳標題（有品項取首項並標示件數，無品項則以發票號碼呈現）。 */
    fun suggestedTitle(isEnglish: Boolean): String {
        val firstName = items.firstOrNull()?.name?.trim().orEmpty()
        return when {
            firstName.isNotEmpty() && items.size > 1 -> {
                if (isEnglish) "$firstName +${items.size - 1}" else "$firstName 等 ${items.size} 項"
            }
            firstName.isNotEmpty() -> firstName
            else -> if (isEnglish) "Invoice $invoiceNumber" else "發票 $invoiceNumber"
        }.take(120)
    }

    /** 組合簡潔備註（含賣方統編與其餘品項清單）。 */
    fun suggestedNotes(isEnglish: Boolean): String {
        val parts = mutableListOf<String>()
        if (sellerBan.isNotBlank() && sellerBan != "00000000") {
            parts += if (isEnglish) "Seller BAN: $sellerBan" else "賣方統編：$sellerBan"
        }
        if (items.size > 1) {
            val detail = items.take(6).joinToString("、") { item ->
                if (item.quantity > 1) "${item.name}×${item.quantity}" else item.name
            }
            parts += detail
        }
        return parts.joinToString(" · ").take(500)
    }
}

sealed interface TaiwanInvoiceParseResult {
    data class Success(val data: TaiwanInvoiceData) : TaiwanInvoiceParseResult
    data object RightSideQrOnly : TaiwanInvoiceParseResult
    data object InvalidFormat : TaiwanInvoiceParseResult
}

object TaiwanInvoiceQrParser {

    private const val MIN_LEFT_QR_LENGTH = 77
    private val INVOICE_NUMBER_REGEX = Regex("^[A-Z]{2}\\d{8}$")
    private val DIGITS_7_REGEX = Regex("^\\d{7}$")
    private val HEX_8_REGEX = Regex("^[0-9A-Fa-f]{8}$")
    private val BAN_REGEX = Regex("^\\d{8}$")
    private val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /**
     * 解析財政部電子發票證明聯 QR Code 原文。
     * - 若掃到右側明細 QR（以 `**` 開頭），回傳 [TaiwanInvoiceParseResult.RightSideQrOnly] 提示改掃左側 QR。
     * - 若格式不符，回傳 [TaiwanInvoiceParseResult.InvalidFormat]。
     */
    fun parse(rawQr: String?): TaiwanInvoiceParseResult {
        val trimmed = rawQr?.trim().orEmpty()
        if (trimmed.isEmpty()) return TaiwanInvoiceParseResult.InvalidFormat
        if (trimmed.startsWith("**")) return TaiwanInvoiceParseResult.RightSideQrOnly
        if (trimmed.length < MIN_LEFT_QR_LENGTH) return TaiwanInvoiceParseResult.InvalidFormat

        val invoiceNumber = trimmed.substring(0, 10).uppercase()
        if (!INVOICE_NUMBER_REGEX.matches(invoiceNumber)) {
            return TaiwanInvoiceParseResult.InvalidFormat
        }

        val rocDateStr = trimmed.substring(10, 17)
        val parsedDate = parseRocDate(rocDateStr) ?: return TaiwanInvoiceParseResult.InvalidFormat

        val randomCode = trimmed.substring(17, 21)
        if (!randomCode.all { it.isDigit() }) {
            return TaiwanInvoiceParseResult.InvalidFormat
        }

        val salesHex = trimmed.substring(21, 29)
        val totalHex = trimmed.substring(29, 37)
        if (!HEX_8_REGEX.matches(salesHex) || !HEX_8_REGEX.matches(totalHex)) {
            return TaiwanInvoiceParseResult.InvalidFormat
        }
        val salesAmount = salesHex.toLongOrNull(16) ?: return TaiwanInvoiceParseResult.InvalidFormat
        val totalAmount = totalHex.toLongOrNull(16) ?: return TaiwanInvoiceParseResult.InvalidFormat
        val effectiveTotal = when {
            totalAmount > 0L -> totalAmount
            salesAmount > 0L -> salesAmount
            else -> return TaiwanInvoiceParseResult.InvalidFormat
        }.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT)

        val buyerBan = trimmed.substring(37, 45).takeIf { BAN_REGEX.matches(it) }.orEmpty()
        val sellerBan = trimmed.substring(45, 53).takeIf { BAN_REGEX.matches(it) }.orEmpty()

        val items = parseOptionalItems(trimmed.substring(MIN_LEFT_QR_LENGTH))

        return TaiwanInvoiceParseResult.Success(
            TaiwanInvoiceData(
                invoiceNumber = invoiceNumber,
                dateIso = parsedDate.format(ISO_DATE_FMT),
                totalAmount = effectiveTotal,
                salesAmount = salesAmount.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
                sellerBan = sellerBan,
                buyerBan = buyerBan,
                items = items
            )
        )
    }

    /** 將 7 碼民國日期（如 `1150318`）精確轉換為西元 [LocalDate]（自動檢核大小月與閏年）。 */
    internal fun parseRocDate(roc7: String): LocalDate? {
        if (!DIGITS_7_REGEX.matches(roc7)) return null
        val rocYear = roc7.substring(0, 3).toIntOrNull() ?: return null
        val month = roc7.substring(3, 5).toIntOrNull() ?: return null
        val day = roc7.substring(5, 7).toIntOrNull() ?: return null
        val adYear = rocYear + 1911
        if (adYear !in 2000..2100) return null
        return runCatching { LocalDate.of(adYear, month, day) }.getOrNull()
    }

    /**
     * 解析左碼第 77 碼後的選填品項區塊（格式 `:**********:<品項數>:<總品項數>:<編碼>:<品名>:<數量>:<單價>:...`）。
     * 支援常見編碼容錯：若品項不完整則安全忽略不影響主金額與日期辨識。
     */
    private fun parseOptionalItems(tail: String): List<TaiwanInvoiceItem> {
        if (tail.isBlank()) return emptyList()
        val segments = tail.trimStart(':').split(':')
        // 標準結構：[0]=廠商自用欄(通常為 "**********" 或空字串), [1]=讀取品項數, [2]=總品項數, [3]=編碼參數(0/1/2), [4..]=品名/數量/單價三元組
        if (segments.size < 7) return emptyList()
        val readCount = segments[1].trim().toIntOrNull()
        val totalCount = segments[2].trim().toIntOrNull()
        val encoding = segments[3].trim()
        if (readCount == null || totalCount == null || encoding !in setOf("0", "1", "2")) {
            return emptyList()
        }
        val items = mutableListOf<TaiwanInvoiceItem>()
        var idx = 4
        while (idx + 2 < segments.size && items.size < 20) {
            val rawName = segments[idx].trim()
            val name = if (encoding == "2" && rawName.isNotEmpty()) {
                runCatching {
                    String(java.util.Base64.getDecoder().decode(rawName), Charsets.UTF_8).trim()
                }.getOrDefault(rawName)
            } else {
                rawName
            }
            val qty = segments[idx + 1].trim().toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 1
            val price = segments[idx + 2].trim().toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
            if (name.isNotEmpty() && !name.all { it == '*' }) {
                items += TaiwanInvoiceItem(
                    name = name.take(60),
                    quantity = qty,
                    unitPrice = price
                )
            }
            idx += 3
        }
        return items
    }
}
