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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors

/**
 * 檔案層級：UI / AI 智慧讀帳單入口前置說明對話框（StatementImportIntroDialog - M3 Expressive）
 * 套用模式：Stateless Composite Dialog（State Hoisting）+ Shared Surface Facade Reuse
 * 原生 API：Material 3 BasicAlertDialog、rememberExpressiveDialogProperties（Compose 1.13 跨視窗模糊）、
 *           FlowRow、pluralStringResource
 *
 * 為什麼這樣設計（Why）：
 * 1. 避免使用者點擊頂部「AI 讀帳單」閃光按鈕或桌面小工具捷徑後，直接跳出系統檔案選擇器而不知所措；
 *    每次進入前固定以簡潔的 M3 Expressive 對話框說明支援檔案、四大帳本分流、跨期自動記憶與隱私承諾。
 * 2. 全面複用專案既有的 `ExpressiveDialogSurface`、`ExpressiveSurfacePanel`、`ExpressiveCard` 與
 *    `MaterialTheme.shapes` tokens，並使用 `rememberExpressiveDialogProperties` 自動支援 Android 17
 *    跨視窗模糊背景與省電降級遮罩。
 * 3. 將內層 UI 抽離為無獨立 Window 的 `internal fun StatementImportIntroDialogContent(...)`，
 *    讓正式彈窗與 `android preview render`（layoutlib）共用，避免直接預覽 Dialog 產出全黑圖。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportIntroDialog(
    learnedRuleCount: Int,
    onSelectPdf: () -> Unit,
    onOpenRulesManager: () -> Unit,
    onDismiss: () -> Unit
) {
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        StatementImportIntroDialogContent(
            learnedRuleCount = learnedRuleCount,
            onSelectPdf = onSelectPdf,
            onOpenRulesManager = onOpenRulesManager,
            onDismiss = onDismiss
        )
    }
}

/**
 * [StatementImportIntroDialog] 之無外層 Window 內容元件，供正式對話框與 `@Preview` 截圖共用。
 *
 * 排版重點：
 * - 頂部採精簡水平 Header（48dp 圖示徽章 + 標題）以節省垂直高度，讓標準手機免捲動即可一覽核心功能。
 * - 中間說明區包在 `weight(1f, fill = false).verticalScroll(...)` 內，底部按鈕列固定不隨內容捲走。
 * - 底部按鈕列採用 `FlowRow`，寬度充足時右對齊並排，窄螢幕英文或大字體模式自動換行防截斷。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun StatementImportIntroDialogContent(
    learnedRuleCount: Int,
    onSelectPdf: () -> Unit,
    onOpenRulesManager: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ExpressiveDialogSurface(
        contentPadding = PaddingValues(20.dp),
        modifier = modifier
            .padding(16.dp)
            .widthIn(max = 440.dp)
            .heightIn(max = 700.dp)
            .testTag("statement_intro_dialog")
    ) {
        // 頂部精簡水平標題列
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
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = stringResource(R.string.statement_intro_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 小螢幕或系統字體放大時允許中間內容自然捲動，確保固定在底部的動作列不被擠出畫面
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.statement_intro_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 重點 1：支援檔案與四大帳本自動分流
            IntroHighlightRow(
                icon = Icons.Default.Description,
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                title = stringResource(R.string.statement_intro_feature_ledgers_title),
                description = stringResource(R.string.statement_intro_feature_ledgers_desc)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("statement_intro_ledger_badges")
                ) {
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_dest_daily),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_dest_installment),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_dest_charity),
                        containerColor = MaterialTheme.semanticColors.almostDoneContainer,
                        contentColor = MaterialTheme.semanticColors.onAlmostDoneContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_dest_mortgage),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                }
            }

            // 重點 2：越用越懂你的跨期自動記憶學習
            IntroHighlightRow(
                icon = Icons.Default.History,
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                title = stringResource(R.string.statement_intro_feature_memory_title),
                description = stringResource(R.string.statement_intro_feature_memory_desc)
            )

            // 重點 3：隱私保護（支援加密 PDF）與從信箱／銀行直接分享小技巧（複用 ExpressiveSurfacePanel）
            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("statement_intro_tips_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntroTipLine(
                        icon = Icons.Default.Lock,
                        text = stringResource(R.string.statement_intro_tip_privacy)
                    )
                    IntroTipLine(
                        icon = Icons.Default.Share,
                        text = stringResource(R.string.statement_intro_tip_share)
                    )
                }
            }

            // 互動快捷列：顯示目前記憶規則數（使用 pluralStringResource 支援英文單複數）並直達管理面板
            ExpressiveCard(
                onClick = onOpenRulesManager,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("statement_intro_manage_rules_btn")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmarks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (learnedRuleCount > 0) {
                                pluralStringResource(
                                    R.plurals.statement_intro_rules_count,
                                    learnedRuleCount,
                                    learnedRuleCount
                                )
                            } else {
                                stringResource(R.string.statement_intro_rules_empty_title)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.statement_intro_rules_manage_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.statement_intro_rules_manage_action),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 固定底部按鈕列：寬度充足時右對齊並排，窄螢幕英文或大字體自動換行避免裁切
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveButton(
                onClick = onDismiss,
                variant = ExpressiveButtonVariant.TEXT,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier.testTag("statement_intro_cancel_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveButton(
                onClick = onSelectPdf,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                modifier = Modifier.testTag("statement_intro_select_pdf_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.statement_intro_primary_btn),
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 說明對話框內的單條重點功能列：左側為圓角語意色圖示徽章，右側為粗體標題、精簡說明與可選附加區塊。
 */
@Composable
internal fun IntroHighlightRow(
    icon: ImageVector,
    iconContainerColor: Color,
    iconTint: Color,
    title: String,
    description: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(32.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(iconContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            extraContent?.invoke()
        }
    }
}

/**
 * 隱私保護與快速分享提示列，以高對比小圖示提升掃讀效率。
 */
@Composable
internal fun IntroTipLine(
    icon: ImageVector,
    text: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f)
        )
    }
}

@Preview(name = "AI Statement Intro - zh-TW", locale = "zh-rTW", widthDp = 412, showBackground = true)
@Composable
private fun StatementImportIntroDialogZhPreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementImportIntroDialogContent(
            learnedRuleCount = 6,
            onSelectPdf = {},
            onOpenRulesManager = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "AI Statement Intro - EN Dark", locale = "en", widthDp = 412, showBackground = true)
@Composable
private fun StatementImportIntroDialogEnDarkPreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        StatementImportIntroDialogContent(
            learnedRuleCount = 0,
            onSelectPdf = {},
            onOpenRulesManager = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "AI Statement Intro - EN Single Rule", locale = "en", widthDp = 360, showBackground = true)
@Composable
private fun StatementImportIntroDialogEnSingleRulePreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementImportIntroDialogContent(
            learnedRuleCount = 1,
            onSelectPdf = {},
            onOpenRulesManager = {},
            onDismiss = {}
        )
    }
}
