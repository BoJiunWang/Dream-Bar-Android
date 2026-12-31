package io.github.bojiunwang.dreambar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.mlkit.common.MlKitException
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.system.InvoiceQrScanner
import io.github.bojiunwang.dreambar.system.InvoiceScanOutcome
import io.github.bojiunwang.dreambar.ui.components.InvoiceScanDialogState
import io.github.bojiunwang.dreambar.ui.components.InvoiceScanIntroDialog
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 電子發票掃描前置說明對話框與掃碼器錯誤分類測試
 * 套用模式：JVM 純函式測試 + Robolectric Jetpack Compose UI 測試
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證 `InvoiceQrScanner.classifyMlKitErrorCode` 可將各類 `MlKitException` 精準歸類為對應狀態，
 *    不再把所有錯誤都混為「叫不出系統掃碼器」。
 * 2. 驗證 `InvoiceScanIntroDialog` 在 `Ready`、`PreparingModule`（下載進度）與英文窄螢幕 `Error`
 *    三種狀態下的按鈕啟停、文案顯示與退路回呼皆正確無誤。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class InvoiceScanIntroAndScannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun classifyMlKitErrorCode_mapsAllKnownScannerErrors() {
        assertEquals(
            InvoiceScanOutcome.Cancelled,
            InvoiceQrScanner.classifyMlKitErrorCode(MlKitException.CODE_SCANNER_CANCELLED, null)
        )
        assertEquals(
            InvoiceScanOutcome.Cancelled,
            InvoiceQrScanner.classifyMlKitErrorCode(MlKitException.CODE_SCANNER_TASK_IN_PROGRESS, null)
        )
        assertEquals(
            InvoiceScanOutcome.PlayServicesOutdated,
            InvoiceQrScanner.classifyMlKitErrorCode(
                MlKitException.CODE_SCANNER_GOOGLE_PLAY_SERVICES_VERSION_TOO_OLD,
                null
            )
        )
        assertEquals(
            InvoiceScanOutcome.CameraUnavailable,
            InvoiceQrScanner.classifyMlKitErrorCode(
                MlKitException.CODE_SCANNER_CAMERA_PERMISSION_NOT_GRANTED,
                null
            )
        )
        assertEquals(
            InvoiceScanOutcome.ModuleDownloadFailed(MlKitException.CODE_SCANNER_UNAVAILABLE),
            InvoiceQrScanner.classifyMlKitErrorCode(
                MlKitException.CODE_SCANNER_UNAVAILABLE,
                "Waiting for the Barcode UI module to be downloaded."
            )
        )
        assertEquals(
            InvoiceScanOutcome.Unavailable(reason = "Internal error", errorCode = MlKitException.INTERNAL),
            InvoiceQrScanner.classifyMlKitErrorCode(MlKitException.INTERNAL, "Internal error")
        )
        assertEquals(
            InvoiceScanOutcome.Unavailable(reason = null, errorCode = MlKitException.INTERNAL),
            InvoiceQrScanner.classifyMlKitErrorCode(MlKitException.INTERNAL, "   ")
        )
    }

    @Test
    fun invoiceScanIntroDialog_readyState_showsInfoAndTriggersStartAndCancel() {
        var startClicks = 0
        var dismissClicks = 0

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                InvoiceScanIntroDialog(
                    state = InvoiceScanDialogState.Ready,
                    onStartScan = { startClicks++ },
                    onFallbackManualEntry = {},
                    onDismiss = { dismissClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("invoice_scan_intro_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("掃描台灣電子發票").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_scan_intro_badges").assertIsDisplayed()
        composeRule.onNodeWithText("消費日期").assertIsDisplayed()
        composeRule.onNodeWithText("總金額").assertIsDisplayed()
        composeRule.onNodeWithText("品項明細").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_scan_intro_tips_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("零相機權限隱私保護", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("invoice_scan_intro_start_btn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, startClicks)

        composeRule.onNodeWithTag("invoice_scan_intro_cancel_btn")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, dismissClicks)
    }

    @Test
    fun invoiceScanIntroDialog_preparingState_showsProgressAndDisablesStartButton() {
        var dismissClicks = 0

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                InvoiceScanIntroDialog(
                    state = InvoiceScanDialogState.PreparingModule(progressPercent = 65),
                    onStartScan = {},
                    onFallbackManualEntry = {},
                    onDismiss = { dismissClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("invoice_scan_intro_progress_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("正在下載系統掃碼元件… 65%").assertIsDisplayed()

        composeRule.onNodeWithTag("invoice_scan_intro_start_btn")
            .assertIsDisplayed()
            .assertIsNotEnabled()

        composeRule.onNodeWithTag("invoice_scan_intro_cancel_btn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, dismissClicks)
    }

    @Test
    @Config(sdk = [36], qualifiers = "en-w360dp-h740dp")
    fun invoiceScanIntroDialog_enNarrowErrorState_showsRetryAndManualFallback() {
        var retryClicks = 0
        var manualClicks = 0

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                InvoiceScanIntroDialog(
                    state = InvoiceScanDialogState.Error(
                        message = "Couldn't download the scanner module right now."
                    ),
                    onStartScan = { retryClicks++ },
                    onFallbackManualEntry = { manualClicks++ },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("invoice_scan_intro_error_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Couldn't download the scanner module right now.").assertIsDisplayed()

        composeRule.onNodeWithTag("invoice_scan_intro_manual_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, manualClicks)

        composeRule.onNodeWithTag("invoice_scan_intro_start_btn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, retryClicks)
        composeRule.onNodeWithText("Try Again").assertIsDisplayed()
    }
}
