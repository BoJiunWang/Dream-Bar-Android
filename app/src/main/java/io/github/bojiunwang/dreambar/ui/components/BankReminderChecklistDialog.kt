package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.window.Dialog
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ReminderNotificationEntry
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 點擊同銀行彙整通知後的清單對話框（M3 Expressive Dialog）
 * 套用模式：Stateless Composite Dialog（State Hoisting + 單向資料流）
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者於通知列點擊單一銀行的彙整繳款提醒進入 App 時，直接彈出焦點明確的清單對話框，
 *    呈現該銀行名稱、提醒時機徽章、本期合計總額與所有子項目明細（金額、剩餘期數、類型）。
 * 2. 點擊任一子項目即可直接跳轉至對應分期帳本或愛心公益頁籤，亦提供一鍵篩選「前往該銀行帳單」，
 *    形成「通知列總覽 → App 內清單核對 → 直達明細操作」的流暢體驗。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun BankReminderChecklistDialog(
    group: BankReminderGroup,
    onDismiss: () -> Unit,
    onSelectEntry: (ReminderNotificationEntry) -> Unit = {},
    onOpenBankInLedger: (String) -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        BankReminderChecklistContent(
            group = group,
            onDismiss = onDismiss,
            onSelectEntry = onSelectEntry,
            onOpenBankInLedger = onOpenBankInLedger
        )
    }
}

/**
 * 抽離無 Window 包裝的內容層，供正式 `Dialog` 與 `layoutlib` `@Preview` 共用（避免預覽黑圖）。
 */
@Composable
internal fun BankReminderChecklistContent(
    group: BankReminderGroup,
    onDismiss: () -> Unit,
    onSelectEntry: (ReminderNotificationEntry) -> Unit = {},
    onOpenBankInLedger: (String) -> Unit = {}
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    ExpressiveDialogSurface(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .testTag("bank_reminder_checklist_dialog")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // 1. 頂部標題列：銀行圖示 + 銀行名稱 + 提醒時機／繳款日徽章 + 關閉鈕
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.bankName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("reminder_dialog_bank_title")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val (leadLabelRes, leadBg, leadFg) = when (group.leadDay) {
                                ReminderLeadDay.ON_DUE_DAY -> Triple(
                                    R.string.reminder_dialog_lead_today,
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer
                                )
                                ReminderLeadDay.ONE_DAY_BEFORE -> Triple(
                                    R.string.reminder_dialog_lead_tomorrow,
                                    MaterialTheme.semanticColors.almostDoneContainer,
                                    MaterialTheme.semanticColors.onAlmostDoneContainer
                                )
                                ReminderLeadDay.THREE_DAYS_BEFORE -> Triple(
                                    R.string.reminder_dialog_lead_in_3_days,
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            ExpressiveBadge(
                                text = stringResource(leadLabelRes),
                                containerColor = leadBg,
                                contentColor = leadFg,
                                horizontalPadding = 8.dp,
                                verticalPadding = 3.dp
                            )
                            if (group.dueDateIso.isNotBlank()) {
                                ExpressiveBadge(
                                    text = stringResource(R.string.reminder_dialog_due_date_label, group.dueDateIso),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textStyle = MaterialTheme.typography.labelSmall.tabular(),
                                    horizontalPadding = 8.dp,
                                    verticalPadding = 3.dp
                                )
                            }
                            if (group.isTestPreview) {
                                ExpressiveBadge(
                                    text = stringResource(R.string.reminder_dialog_test_preview_badge),
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    horizontalPadding = 8.dp,
                                    verticalPadding = 3.dp
                                )
                            }
                        }
                    }
                    ExpressiveIconButton(
                        onClick = onDismiss,
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("reminder_dialog_close_icon_btn")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. 本期合計摘要卡（總筆數 + 總金額）
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.reminder_dialog_total_label, group.entryCount),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "NT$${numFmt.format(group.totalAmount)}",
                            style = MaterialTheme.typography.headlineSmallEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("reminder_dialog_total_amount")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.reminder_dialog_tap_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 3. 子項目清單（支援捲動，項目較多時維持舒適對話框高度）
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .testTag("reminder_dialog_entries_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = group.entries,
                        key = { "${it.type.name}_${it.id}_${it.title}" }
                    ) { entry ->
                        ReminderChecklistEntryCard(
                            entry = entry,
                            formattedAmount = "NT$${numFmt.format(entry.amount)}",
                            onClick = { onSelectEntry(entry) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))

                // 4. 底部操作列：一鍵篩選該銀行帳單 + 關閉
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (group.hasInstallments && !group.isTestPreview) {
                        ExpressiveButton(
                            onClick = { onOpenBankInLedger(group.bankName) },
                            variant = ExpressiveButtonVariant.OUTLINED,
                            size = ExpressiveButtonSize.SMALL,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reminder_dialog_open_bank_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.reminder_dialog_open_bank_ledger),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    ExpressiveButton(
                        onClick = onDismiss,
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        modifier = Modifier
                            .then(
                                if (group.hasInstallments && !group.isTestPreview) {
                                    Modifier.weight(0.7f)
                                } else {
                                    Modifier.fillMaxWidth()
                                }
                            )
                            .testTag("reminder_dialog_close_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.action_close),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
}

@Composable
private fun ReminderChecklistEntryCard(
    entry: ReminderNotificationEntry,
    formattedAmount: String,
    onClick: () -> Unit
) {
    val isCharity = entry.type == ReminderEntryType.CHARITY_DONATION
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminder_dialog_entry_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(
                        if (isCharity) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCharity) {
                        Icons.Default.VolunteerActivism
                    } else {
                        Icons.Default.CreditCard
                    },
                    contentDescription = null,
                    tint = if (isCharity) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitleText = when {
                    isCharity -> buildString {
                        append(stringResource(R.string.reminder_dialog_type_charity))
                        if (entry.subtitle.isNotBlank()) {
                            append(" · ")
                            append(entry.subtitle)
                        }
                    }
                    entry.remainingPeriods != null && entry.totalPeriods != null && entry.totalPeriods > 0 ->
                        stringResource(
                            R.string.reminder_dialog_progress_periods,
                            entry.remainingPeriods,
                            entry.totalPeriods
                        )
                    entry.remainingPeriods != null ->
                        stringResource(R.string.reminder_dialog_remaining_periods, entry.remainingPeriods)
                    else -> stringResource(R.string.reminder_dialog_type_installment)
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formattedAmount,
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Preview(name = "Bank Reminder Checklist (zh-TW)", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun BankReminderChecklistDialogPreviewZh() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
        BankReminderChecklistContent(
            group = BankReminderGroup(
                bankName = "兆豐銀行",
                leadDay = ReminderLeadDay.THREE_DAYS_BEFORE,
                dueDateIso = "2026-12-18",
                entries = listOf(
                    ReminderNotificationEntry("1", ReminderEntryType.INSTALLMENT, "祥建家電", 5227L, 3, 12),
                    ReminderNotificationEntry("2", ReminderEntryType.INSTALLMENT, "威特家電", 2636L, 6, 12),
                    ReminderNotificationEntry("3", ReminderEntryType.INSTALLMENT, "國都汽車", 1388L, 10, 12),
                    ReminderNotificationEntry("4", ReminderEntryType.INSTALLMENT, "HOLA", 550L, 10, 12),
                    ReminderNotificationEntry("5", ReminderEntryType.INSTALLMENT, "Google AI", 295L, 10, 12)
                )
            ),
            onDismiss = {}
        )
    }
}

@Preview(name = "Bank Reminder Checklist (en)", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun BankReminderChecklistDialogPreviewEn() {
    InstallmentLedgerTheme(language = AppLanguage.EN, dynamicColor = false) {
        BankReminderChecklistContent(
            group = BankReminderGroup(
                bankName = "Mega Bank",
                leadDay = ReminderLeadDay.ON_DUE_DAY,
                dueDateIso = "2026-12-18",
                entries = listOf(
                    ReminderNotificationEntry("1", ReminderEntryType.INSTALLMENT, "Home Appliances", 5227L, 3, 12),
                    ReminderNotificationEntry("2", ReminderEntryType.CHARITY_DONATION, "Children Welfare", 1000L, subtitle = "Credit Card")
                )
            ),
            onDismiss = {}
        )
    }
}
