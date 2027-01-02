package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme

/**
 * 檔案層級：UI / 台灣電子發票掃描入口前置說明對話框（InvoiceScanIntroDialog - M3 Expressive）
 * 套用模式：State Pattern（[InvoiceScanDialogState]）+ Stateless Composite Dialog（State Hoisting）
 * 原生 API：Material 3 BasicAlertDialog、rememberExpressiveDialogProperties、
 *           LoadingIndicator、LinearWavyProgressIndicator、FlowRow
 *
 * 為什麼這樣設計（Why）：
 * 1. 與 [StatementImportIntroDialog] 保持一致的「先說明、再啟動」操作體驗，避免使用者點擊 QR 圖示後
 *    直接觸發系統掃碼器或因側載 APK 首次下載模組而一頭霧水。
 * 2. 全面複用專案既有的 `ExpressiveDialogSurface`、`ExpressiveSurfacePanel`、`ExpressiveBadge`、
 *    `ExpressiveButton`、`ExpressiveLinearProgressBar` 與同層的 `IntroHighlightRow` / `IntroTipLine`，
 *    不重複刻畫相似排版。
 * 3. 將內層 UI 抽離為無獨立 Window 的 `internal fun InvoiceScanIntroDialogContent(...)`，
 *    讓正式彈窗與 `android preview render`（layoutlib）共用，避免直接預覽 Dialog 產出全黑圖。
 */
@Immutable
sealed interface InvoiceScanDialogState {
    /** 預設說明狀態，等待使用者確認開始掃描。 */
    data object Ready : InvoiceScanDialogState

    /** 掃碼動態模組下載準備中（[progressPercent] 為 0..100，或 `null` 表示不確定進度）。 */
    data class PreparingModule(val progressPercent: Int?) : InvoiceScanDialogState

    /** 前置檢查或下載／啟動失敗，提供清楚說明、重試與手動快記退路。 */
    data class Error(val message: String) : InvoiceScanDialogState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceScanIntroDialog(
    state: InvoiceScanDialogState,
    onStartScan: () -> Unit,
    onFallbackManualEntry: () -> Unit,
    onDismiss: () -> Unit
) {
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        InvoiceScanIntroDialogContent(
            state = state,
            onStartScan = onStartScan,
            onFallbackManualEntry = onFallbackManualEntry,
            onDismiss = onDismiss
        )
    }
}

/**
 * [InvoiceScanIntroDialog] 之無外層 Window 內容元件，供正式對話框與 `@Preview` 截圖共用。
 *
 * 狀態回饋設計：
 * - [InvoiceScanDialogState.Ready]：顯示支援條碼說明、解析欄位徽章、隱私與首次下載提示。
 * - [InvoiceScanDialogState.PreparingModule]：額外顯示下載進度卡片（有百分比時套用確定式波浪進度條，
 *   否則套用不定式 `LinearWavyProgressIndicator`），並暫時停用主按鈕以防重複觸發。
 * - [InvoiceScanDialogState.Error]：顯示友善錯誤說明卡與「改用手動 3 秒快記」退路按鈕，
 *   主按鈕切換為「再試一次」。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun InvoiceScanIntroDialogContent(
    state: InvoiceScanDialogState,
    onStartScan: () -> Unit,
    onFallbackManualEntry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPreparing = state is InvoiceScanDialogState.PreparingModule
    val isError = state is InvoiceScanDialogState.Error

    ExpressiveDialogSurface(
        contentPadding = PaddingValues(20.dp),
        modifier = modifier
            .padding(16.dp)
            .widthIn(max = 440.dp)
            .heightIn(max = 700.dp)
            .testTag("invoice_scan_intro_dialog")
    ) {
        // 頂部精簡水平標題列（與 StatementImportIntroDialog 對齊）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = stringResource(R.string.invoice_scan_intro_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 小螢幕或大字體模式允許中間區塊自然捲動，確保固定底部動作列始終可點
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.invoice_scan_intro_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 重點 1：台灣紙本電子發票左側 QR 與自動解析欄位徽章
            IntroHighlightRow(
                icon = Icons.Default.QrCode2,
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                title = stringResource(R.string.invoice_scan_intro_feature_left_qr_title),
                description = stringResource(R.string.invoice_scan_intro_feature_left_qr_desc)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("invoice_scan_intro_badges")
                ) {
                    ExpressiveBadge(
                        text = stringResource(R.string.invoice_scan_intro_badge_date),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.invoice_scan_intro_badge_amount),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.invoice_scan_intro_badge_items),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                }
            }

            // 重點 2：掃描成功自動預填快記表單
            IntroHighlightRow(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                title = stringResource(R.string.invoice_scan_intro_feature_prefill_title),
                description = stringResource(R.string.invoice_scan_intro_feature_prefill_desc)
            )

            // 重點 3：零相機權限隱私保護與首次下載說明
            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("invoice_scan_intro_tips_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntroTipLine(
                        icon = Icons.Default.Lock,
                        text = stringResource(R.string.invoice_scan_intro_tip_privacy)
                    )
                    IntroTipLine(
                        icon = Icons.Default.CloudDownload,
                        text = stringResource(R.string.invoice_scan_intro_tip_first_download)
                    )
                }
            }

            // 狀態面板 A：首次向 Google Play 服務下載掃碼動態模組
            if (state is InvoiceScanDialogState.PreparingModule) {
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("invoice_scan_intro_progress_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LoadingIndicator(modifier = Modifier.size(22.dp))
                            val statusText = state.progressPercent?.let { pct ->
                                stringResource(R.string.invoice_scan_intro_preparing_pct_fmt, pct)
                            } ?: stringResource(R.string.invoice_scan_intro_preparing)
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        val pct = state.progressPercent
                        if (pct != null) {
                            ExpressiveLinearProgressBar(
                                progress = (pct / 100f).coerceIn(0f, 1f),
                                activeColor = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            ExpressiveIndeterminateProgressBar(
                                activeColor = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 狀態面板 B：掃碼模組下載失敗／Play 服務版本過舊／相機不可用
            if (state is InvoiceScanDialogState.Error) {
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("invoice_scan_intro_error_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        ExpressiveButton(
                            onClick = onFallbackManualEntry,
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.EXTRA_SMALL,
                            hasStartIcon = true,
                            modifier = Modifier.testTag("invoice_scan_intro_manual_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.invoice_scan_intro_manual_btn),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 固定底部按鈕列：窄螢幕英文或大字體自動換行防截斷
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveButton(
                onClick = onDismiss,
                variant = ExpressiveButtonVariant.TEXT,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier.testTag("invoice_scan_intro_cancel_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveButton(
                onClick = onStartScan,
                enabled = !isPreparing,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                modifier = Modifier.testTag("invoice_scan_intro_start_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        when {
                            isPreparing -> R.string.invoice_scan_intro_preparing_btn
                            isError -> R.string.invoice_scan_intro_retry_btn
                            else -> R.string.invoice_scan_intro_primary_btn
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Preview(name = "Invoice Scan Intro - zh-TW Ready", locale = "zh-rTW", widthDp = 412, showBackground = true)
@Composable
private fun InvoiceScanIntroDialogZhReadyPreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        InvoiceScanIntroDialogContent(
            state = InvoiceScanDialogState.Ready,
            onStartScan = {},
            onFallbackManualEntry = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Invoice Scan Intro - zh-TW Preparing", locale = "zh-rTW", widthDp = 412, showBackground = true)
@Composable
private fun InvoiceScanIntroDialogZhPreparingPreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        InvoiceScanIntroDialogContent(
            state = InvoiceScanDialogState.PreparingModule(progressPercent = 65),
            onStartScan = {},
            onFallbackManualEntry = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Invoice Scan Intro - EN Dark Ready", locale = "en", widthDp = 412, showBackground = true)
@Composable
private fun InvoiceScanIntroDialogEnDarkReadyPreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        InvoiceScanIntroDialogContent(
            state = InvoiceScanDialogState.Ready,
            onStartScan = {},
            onFallbackManualEntry = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Invoice Scan Intro - EN Narrow Error", locale = "en", widthDp = 360, showBackground = true)
@Composable
private fun InvoiceScanIntroDialogEnNarrowErrorPreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        InvoiceScanIntroDialogContent(
            state = InvoiceScanDialogState.Error(
                message = "Couldn't download the scanner module right now. Check your internet connection & Google Play services and retry, or log manually."
            ),
            onStartScan = {},
            onFallbackManualEntry = {},
            onDismiss = {}
        )
    }
}
