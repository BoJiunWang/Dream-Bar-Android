package io.github.bojiunwang.dreambar.system

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.common.Feature
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.common.api.OptionalModuleApi
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceData
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceParseResult
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceQrParser
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 檔案層級：System / 原生系統整合層（Google Code Scanner Adapter）
 * 套用模式：Adapter Pattern + Facade Pattern
 * 原生 API：Google Play Services Code Scanner (`GmsBarcodeScanning`)、`ModuleInstall`
 *
 * 為什麼這樣設計（Why）：
 * 1. Google Code Scanner 透過 Google Play Services 系統級介面提供 QR Code 掃描，
 *    App 完全無需宣告或向使用者索取 `CAMERA` 危險權限，符合 Google Play 最小權限原則。
 * 2. 透過側載（如 GitHub Release APK）安裝時，Play 商店不會在安裝階段預載 `barcode_ui` 與
 *    `vision.barcode` 動態模組；若直接呼叫 `startScan()` 容易回傳 `CODE_SCANNER_UNAVAILABLE`
 *    （"Waiting for the Barcode UI module to be downloaded."）。因此先透過 `ModuleInstall`
 *    檢查並主動觸發下載與進度回報，讓使用者可看見下載進度並在備妥後自動開啟掃碼器。
 * 3. 以 Adapter 封裝 Android `Context`、`GMS Task` 與 `MlKitException` 錯誤分類，
 *    讓 UI 層只處理乾淨的 [InvoiceScanOutcome] 狀態，並可針對錯誤碼獨立撰寫 JVM 單元測試。
 */
sealed interface InvoiceScanOutcome {
    data class Success(val invoice: TaiwanInvoiceData) : InvoiceScanOutcome
    data object RightSideQrOnly : InvoiceScanOutcome
    data object InvalidQr : InvoiceScanOutcome
    data object Cancelled : InvoiceScanOutcome
    data object PlayServicesOutdated : InvoiceScanOutcome
    data class ModuleDownloadFailed(val errorCode: Int? = null) : InvoiceScanOutcome
    data object CameraUnavailable : InvoiceScanOutcome
    data class Unavailable(val reason: String?, val errorCode: Int? = null) : InvoiceScanOutcome
}

object InvoiceQrScanner {

    private const val TAG = "InvoiceQrScanner"
    private const val MIN_GMS_APK_VERSION = 221500000
    private const val SCAN_BARCODE_ACTION = "com.google.android.gms.mlkit.ACTION_SCAN_BARCODE"
    private const val GMS_PACKAGE = "com.google.android.gms"

    /**
     * `GmsBarcodeScanning.startScan()` 內部除了 `mlkit.barcode.ui`（由 scanner 本身宣告）外，
     * 也會檢查 `vision.barcode` 可選模組；一併納入 `ModuleInstall` 可避免下載完 UI 模組後仍缺解碼核心。
     */
    private val barcodeFeatureApi = OptionalModuleApi {
        arrayOf(Feature("vision.barcode", 1L))
    }

    /**
     * 檢查並按需下載掃碼模組，備妥後啟動零權限系統掃描器掃描台灣紙本電子發票左側 QR Code。
     *
     * @param onDownloading 模組尚未就緒、正在向 Google Play 服務下載時回呼（0..100 或 `null` 表示不確定進度）
     * @param onLaunchingScanner 模組已就緒、即將呼叫系統掃碼畫面時回呼，讓呼叫端收合前置說明對話框
     * @param onResult 掃描或前置檢查之最終結果
     * @return 取消句柄；若使用者在下載途中關閉對話框，呼叫此函式可註銷監聽並防止後續誤開掃碼器
     */
    fun prepareAndScanTaiwanInvoiceQr(
        context: Context,
        onDownloading: (progressPercent: Int?) -> Unit,
        onLaunchingScanner: () -> Unit,
        onResult: (InvoiceScanOutcome) -> Unit
    ): () -> Unit {
        val apkVersion = runCatching {
            GoogleApiAvailabilityLight.getInstance().getApkVersion(context)
        }.getOrDefault(0)
        if (apkVersion in 1 until MIN_GMS_APK_VERSION) {
            onResult(InvoiceScanOutcome.PlayServicesOutdated)
            return {}
        }

        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()

        val scanner = runCatching {
            GmsBarcodeScanning.getClient(context, options)
        }.getOrElse { err ->
            Log.w(TAG, "Failed to create GmsBarcodeScanner client", err)
            onResult(classifyScannerException(err))
            return {}
        }

        val moduleInstallClient = runCatching {
            ModuleInstall.getClient(context)
        }.getOrElse { err ->
            Log.w(TAG, "ModuleInstall unavailable, falling back to direct startScan()", err)
            onLaunchingScanner()
            launchScan(scanner, onResult)
            return {}
        }

        // 以 AtomicBoolean 確保下載監聽、installModules 回呼與取消句柄只會收斂到單一終態
        val finished = AtomicBoolean(false)
        var activeListener: InstallStatusListener? = null

        val unregisterActiveListener: () -> Unit = {
            activeListener?.let { listener ->
                try {
                    moduleInstallClient.unregisterListener(listener)
                } catch (_: Exception) {
                    // 監聽器可能已自動釋放，安全略過
                }
            }
            activeListener = null
        }

        val cancelHandle: () -> Unit = {
            finished.set(true)
            unregisterActiveListener()
        }

        moduleInstallClient.areModulesAvailable(scanner, barcodeFeatureApi)
            .addOnSuccessListener { availability ->
                if (finished.get()) return@addOnSuccessListener

                if (availability.areModulesAvailable() && isScannerActivityResolvable(context)) {
                    if (finished.compareAndSet(false, true)) {
                        onLaunchingScanner()
                        launchScan(scanner, onResult)
                    }
                    return@addOnSuccessListener
                }

                // 動態模組缺失（側載 APK 常見）：立即通知 UI 顯示下載進度並主動觸發安裝
                onDownloading(null)

                val listener = InstallStatusListener { update ->
                    if (finished.get()) return@InstallStatusListener

                    val progressPercent = update.progressInfo?.let { info ->
                        if (info.totalBytesToDownload > 0L) {
                            ((info.bytesDownloaded * 100L) / info.totalBytesToDownload)
                                .toInt()
                                .coerceIn(0, 100)
                        } else {
                            null
                        }
                    }
                    onDownloading(progressPercent)

                    when (update.installState) {
                        ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> {
                            unregisterActiveListener()
                            if (finished.compareAndSet(false, true)) {
                                onLaunchingScanner()
                                launchScan(scanner, onResult)
                            }
                        }
                        ModuleInstallStatusUpdate.InstallState.STATE_FAILED -> {
                            unregisterActiveListener()
                            if (finished.compareAndSet(false, true)) {
                                Log.w(TAG, "Module install failed with code=${update.errorCode}")
                                onResult(InvoiceScanOutcome.ModuleDownloadFailed(update.errorCode))
                            }
                        }
                        ModuleInstallStatusUpdate.InstallState.STATE_CANCELED -> {
                            unregisterActiveListener()
                            if (finished.compareAndSet(false, true)) {
                                onResult(InvoiceScanOutcome.Cancelled)
                            }
                        }
                    }
                }
                activeListener = listener

                val request = ModuleInstallRequest.newBuilder()
                    .addApi(scanner)
                    .addApi(barcodeFeatureApi)
                    .setListener(listener)
                    .build()

                moduleInstallClient.installModules(request)
                    .addOnSuccessListener { installResponse ->
                        if (installResponse.areModulesAlreadyInstalled()) {
                            unregisterActiveListener()
                            if (finished.compareAndSet(false, true)) {
                                onLaunchingScanner()
                                launchScan(scanner, onResult)
                            }
                        }
                    }
                    .addOnFailureListener { err ->
                        unregisterActiveListener()
                        if (finished.compareAndSet(false, true)) {
                            Log.w(TAG, "installModules request failed", err)
                            onResult(classifyScannerException(err))
                        }
                    }
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "areModulesAvailable failed, falling back to direct startScan()", err)
                if (finished.compareAndSet(false, true)) {
                    onLaunchingScanner()
                    launchScan(scanner, onResult)
                }
            }

        return cancelHandle
    }

    /** 啟動 Google Play 系統掃碼器，並將條碼原文交由 [TaiwanInvoiceQrParser] 解析。 */
    private fun launchScan(
        scanner: GmsBarcodeScanner,
        onResult: (InvoiceScanOutcome) -> Unit
    ) {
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
                Log.w(TAG, "startScan failed", err)
                onResult(classifyScannerException(err))
            }
    }

    /** 檢查 Google Play 服務的掃碼 Activity 是否已可透過 PackageManager 解析。 */
    private fun isScannerActivityResolvable(context: Context): Boolean = runCatching {
        val intent = Intent(SCAN_BARCODE_ACTION).setPackage(GMS_PACKAGE)
        intent.resolveActivity(context.applicationContext.packageManager) != null
    }.getOrDefault(false)

    /** 將 ML Kit 例外轉譯為語意明確的 [InvoiceScanOutcome]，供單元測試直接驗證。 */
    internal fun classifyScannerException(err: Throwable): InvoiceScanOutcome =
        if (err is MlKitException) {
            classifyMlKitErrorCode(err.errorCode, err.localizedMessage)
        } else {
            InvoiceScanOutcome.Unavailable(reason = err.localizedMessage)
        }

    /** 純函式：依 [MlKitException] 錯誤碼分類對應結果，避免 UI 層顯示籠統不可用訊息。 */
    internal fun classifyMlKitErrorCode(
        errorCode: Int,
        message: String?
    ): InvoiceScanOutcome = when (errorCode) {
        MlKitException.CODE_SCANNER_CANCELLED,
        MlKitException.CODE_SCANNER_TASK_IN_PROGRESS -> InvoiceScanOutcome.Cancelled
        MlKitException.CODE_SCANNER_GOOGLE_PLAY_SERVICES_VERSION_TOO_OLD ->
            InvoiceScanOutcome.PlayServicesOutdated
        MlKitException.CODE_SCANNER_CAMERA_PERMISSION_NOT_GRANTED ->
            InvoiceScanOutcome.CameraUnavailable
        MlKitException.CODE_SCANNER_UNAVAILABLE ->
            InvoiceScanOutcome.ModuleDownloadFailed(errorCode)
        else -> InvoiceScanOutcome.Unavailable(
            reason = message?.takeIf { it.isNotBlank() },
            errorCode = errorCode
        )
    }
}
