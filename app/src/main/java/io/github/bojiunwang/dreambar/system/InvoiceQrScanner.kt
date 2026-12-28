package io.github.bojiunwang.dreambar.system

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceData
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceParseResult
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceQrParser

/**
 * 檔案層級：System / 原生系統整合層（Google Code Scanner Adapter）
 * 套用模式：Adapter Pattern + Facade Pattern
 * 原生 API：Google Play Services Code Scanner (`GmsBarcodeScanning`)
 *
 * 為什麼這樣設計（Why）：
 * 1. Google Code Scanner 透過 Google Play Services 系統級介面提供 QR Code 掃描，
 *    App 完全無需宣告或向使用者索取 `CAMERA` 危險權限，符合 Google Play 最小權限原則。
 * 2. 以 Adapter 封裝 Android `Context` 與 GMS Task 回呼，並直接串接純 Kotlin 的
 *    [TaiwanInvoiceQrParser]，讓 UI 層只處理乾淨的 [InvoiceScanOutcome] 狀態。
 * 3. 若裝置未安裝 Google Play Services 或模組尚未下載，透過 `Unavailable` 優雅降級並提示使用者手動輸入。
 */
sealed interface InvoiceScanOutcome {
    data class Success(val invoice: TaiwanInvoiceData) : InvoiceScanOutcome
    data object RightSideQrOnly : InvoiceScanOutcome
    data object InvalidQr : InvoiceScanOutcome
    data object Cancelled : InvoiceScanOutcome
    data class Unavailable(val reason: String?) : InvoiceScanOutcome
}

object InvoiceQrScanner {

    /**
     * 啟動零權限系統掃描器掃描台灣紙本電子發票左側 QR Code，
     * 並將掃描結果自動轉換為 [InvoiceScanOutcome]。
     */
    fun scanTaiwanInvoiceQr(
        context: Context,
        onResult: (InvoiceScanOutcome) -> Unit
    ) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()

        val scanner = runCatching {
            GmsBarcodeScanning.getClient(context, options)
        }.getOrElse { err ->
            onResult(InvoiceScanOutcome.Unavailable(err.localizedMessage))
            return
        }

        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue.orEmpty()
                when (val parsed = TaiwanInvoiceQrParser.parse(raw)) {
                    is TaiwanInvoiceParseResult.Success -> onResult(InvoiceScanOutcome.Success(parsed.data))
                    TaiwanInvoiceParseResult.RightSideQrOnly -> onResult(InvoiceScanOutcome.RightSideQrOnly)
                    TaiwanInvoiceParseResult.InvalidFormat -> onResult(InvoiceScanOutcome.InvalidQr)
                }
            }
            .addOnCanceledListener {
                onResult(InvoiceScanOutcome.Cancelled)
            }
            .addOnFailureListener { err ->
                onResult(InvoiceScanOutcome.Unavailable(err.localizedMessage))
            }
    }
}
