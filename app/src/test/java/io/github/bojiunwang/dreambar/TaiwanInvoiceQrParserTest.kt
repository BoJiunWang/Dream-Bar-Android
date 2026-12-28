package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceParseResult
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檔案層級：Test / 台灣電子發票證明聯 QR Code 解析引擎單元測試（純 JVM）
 * 套用模式：Parser Boundary & Contract Testing
 *
 * 為什麼這樣設計（Why）：
 * 確保財政部 77 碼標準左側 QR Code 的字軌號碼、民國閏年日期、十六進位銷售額／總額、
 * 賣方統編與冒號分隔品項明細皆能精準解析，且能正確辨識誤掃右側 `**` QR 與畸形字串。
 */
class TaiwanInvoiceQrParserTest {

    private fun buildLeftQr(
        invoiceNumber: String = "AB12345678",
        rocDate: String = "1150318",
        randomCode: String = "4321",
        salesHex: String = "00000100",
        totalHex: String = "0000010D",
        buyerBan: String = "00000000",
        sellerBan: String = "22555003",
        cipher24: String = "ABCDEFGHIJKLMNOPQRSTUVWX",
        tail: String = ""
    ): String = "$invoiceNumber$rocDate$randomCode$salesHex$totalHex$buyerBan$sellerBan$cipher24$tail"

    @Test
    fun validLeftQrWithItems_parsesInvoiceDateHexAmountsAndItems() {
        val raw = buildLeftQr(
            invoiceNumber = "CD87654321",
            rocDate = "1150520",
            salesHex = "000000FA", // 250
            totalHex = "00000107", // 263
            sellerBan = "53901234",
            tail = ":**********:2:2:1:拿鐵咖啡:1:145:可頌麵包:2:59"
        )

        val result = TaiwanInvoiceQrParser.parse(raw)
        assertTrue(result is TaiwanInvoiceParseResult.Success)
        val data = (result as TaiwanInvoiceParseResult.Success).data

        assertEquals("CD87654321", data.invoiceNumber)
        assertEquals("2026-05-20", data.dateIso)
        assertEquals(250L, data.salesAmount)
        assertEquals(263L, data.totalAmount)
        assertEquals("53901234", data.sellerBan)
        assertEquals(2, data.items.size)
        assertEquals("拿鐵咖啡", data.items[0].name)
        assertEquals(1, data.items[0].quantity)
        assertEquals(145L, data.items[0].unitPrice)
        assertEquals("拿鐵咖啡 等 2 項", data.suggestedTitle(isEnglish = false))
        assertEquals("拿鐵咖啡 +1", data.suggestedTitle(isEnglish = true))
        assertTrue(data.suggestedNotes(isEnglish = false).contains("53901234"))
    }

    @Test
    fun leapYearRocDate_parsesValidFeb29AndRejectsNonLeapYear() {
        // 民國 113 年 = 2024 閏年
        val leapResult = TaiwanInvoiceQrParser.parse(buildLeftQr(rocDate = "1130229"))
        assertTrue(leapResult is TaiwanInvoiceParseResult.Success)
        assertEquals("2024-02-29", (leapResult as TaiwanInvoiceParseResult.Success).data.dateIso)

        // 民國 114 年 = 2025 平年，2/29 應視為無效格式
        val nonLeapResult = TaiwanInvoiceQrParser.parse(buildLeftQr(rocDate = "1140229"))
        assertEquals(TaiwanInvoiceParseResult.InvalidFormat, nonLeapResult)
    }

    @Test
    fun rightSideQrAndMalformedPayloads_areRejectedSafely() {
        assertEquals(
            TaiwanInvoiceParseResult.RightSideQrOnly,
            TaiwanInvoiceQrParser.parse("**:餅乾:1:45:飲料:1:35")
        )
        assertEquals(TaiwanInvoiceParseResult.InvalidFormat, TaiwanInvoiceQrParser.parse(""))
        assertEquals(TaiwanInvoiceParseResult.InvalidFormat, TaiwanInvoiceQrParser.parse("https://example.com"))
        assertEquals(
            TaiwanInvoiceParseResult.InvalidFormat,
            TaiwanInvoiceQrParser.parse(buildLeftQr(salesHex = "00000000", totalHex = "00000000"))
        )
    }

    @Test
    fun base64Utf8EncodingAndCustomMerchantField_decodeItemsCorrectly() {
        val latteB64 = java.util.Base64.getEncoder().encodeToString("拿鐵咖啡".toByteArray(Charsets.UTF_8))
        val raw = buildLeftQr(
            invoiceNumber = "EF11223344",
            rocDate = "1151228",
            salesHex = "00000064",
            totalHex = "00000069",
            tail = ":STORE01:1:1:2:$latteB64:1:105"
        )
        val result = TaiwanInvoiceQrParser.parse(raw)
        assertTrue(result is TaiwanInvoiceParseResult.Success)
        val data = (result as TaiwanInvoiceParseResult.Success).data
        assertEquals(1, data.items.size)
        assertEquals("拿鐵咖啡", data.items[0].name)
        assertEquals(105L, data.items[0].unitPrice)
    }

    @Test
    fun nonDigitRandomCode_isRejected() {
        assertEquals(
            TaiwanInvoiceParseResult.InvalidFormat,
            TaiwanInvoiceQrParser.parse(buildLeftQr(randomCode = "12AB"))
        )
    }
}
