package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.SpriteChatMessage
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType

/**
 * 檔案層級：UI / 圓夢小精靈多輪對話子元件群組
 * 套用模式：Stateless Composite Pattern（MCU 金白水清語意色票 + Material Design 3 Expressive）
 *
 * 為什麼這樣設計（Why）：
 * 移除舊版常駐 6 語氣列、4 維度列與微決策 A/B 卡，改為範圍聲明條、帳本過期提示條、
 * 非對稱對話氣泡與純文字建議追問 Chip 列；同時保留供 `ToolsSettingsScreen` 與
 * `CoachLearningDialog` 共用的 `spriteVoiceStyleLabelRes` 單一真相源。
 */

/** 統一對應 6 種 AI 語氣風格的多語系標籤資源 ID（跨設定頁與小精靈共用）。 */
fun spriteVoiceStyleLabelRes(style: SpriteVoiceStyle): Int = when (style) {
    SpriteVoiceStyle.WARM_HUMOR -> R.string.sprite_style_warm_humor
    SpriteVoiceStyle.SHARP_REALIST -> R.string.sprite_style_sharp_realist
    SpriteVoiceStyle.FORMAL_ADVISOR -> R.string.sprite_style_formal
    SpriteVoiceStyle.BIBLE_WISDOM -> R.string.sprite_style_bible
    SpriteVoiceStyle.GENTLE_POETIC -> R.string.sprite_style_poetic
    SpriteVoiceStyle.CRISP_COACH -> R.string.sprite_style_coach
}

/** 固定於討論串頂端的簡潔鎖定範圍聲明條（不曝露內部 `Scope=...` AI Prompt 技術明細）。 */
@Composable
fun SpriteScopeManifestBar(
    scopeLabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_scope_manifest_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.sprite_scope_locked_label, scopeLabel),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** 當目前討論串的 `ledgerFingerprint` 與最新帳本不同時顯示的非干擾式更新提示條。 */
@Composable
fun SpriteStaleLedgerBanner(
    onRefreshWithLatest: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_stale_ledger_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.sprite_stale_ledger_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f)
            )
            // 使用與外層 tertiaryContainer 嚴格成對的 M3 Token 反相膠囊按鈕，確保動態配色下仍維持高對比度
            ExpressiveButton(
                onClick = onRefreshWithLatest,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.tertiaryContainer
                ),
                modifier = Modifier.testTag("sprite_stale_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.sprite_stale_refresh_btn))
            }
        }
    }
}

/** Turn 1+ 非對稱對話氣泡（使用者右對齊 `primaryContainer`、小精靈左對齊 `surfaceContainerLow`）。 */
@Composable
fun SpriteChatBubble(
    message: SpriteChatMessage,
    onFocusRecord: (TargetRecordType, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isUser = message.role == SpriteChatRole.USER
    val shape = if (isUser) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp)
    }
    val containerColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_bubble_${message.id}"),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = shape,
            color = containerColor,
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 316.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
                if (!isUser &&
                    (message.referencedRecordType == TargetRecordType.INSTALLMENT ||
                        message.referencedRecordType == TargetRecordType.MORTGAGE ||
                        message.referencedRecordType == TargetRecordType.DAILY_EXPENSE)
                ) {
                    val cta = message.referencedCtaLabel
                        ?: stringResource(R.string.sprite_focus_record_fallback)
                    HighlightedRecordLinkCard(
                        recordName = cta,
                        recordType = message.referencedRecordType,
                        ctaLabel = cta,
                        onFocusClick = {
                            onFocusRecord(message.referencedRecordType, message.referencedRecordId.orEmpty())
                        }
                    )
                }
            }
        }
    }
}

/** 可直接點按送出追問的純文字建議問題 Chip 列（取代舊版 6-enum `FollowUpChipsSection`）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpriteSuggestedFollowUpsRow(
    suggestions: List<String>,
    enabled: Boolean,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (suggestions.isEmpty()) return
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_suggested_followups_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        suggestions.forEachIndexed { idx, suggestion ->
            ExpressiveSelectChip(
                label = suggestion,
                selected = false,
                enabled = enabled,
                showCheckmark = false,
                onClick = { onSuggestionClick(suggestion) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.testTag("sprite_suggested_followup_$idx")
            )
        }
    }
}

/** AI 建議聚焦之分期／房貸／日常小帳聯動跳轉卡。 */
@Composable
fun HighlightedRecordLinkCard(
    recordName: String,
    recordType: TargetRecordType,
    ctaLabel: String?,
    onFocusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (recordType != TargetRecordType.INSTALLMENT &&
        recordType != TargetRecordType.MORTGAGE &&
        recordType != TargetRecordType.DAILY_EXPENSE
    ) {
        return
    }
    val icon = when (recordType) {
        TargetRecordType.INSTALLMENT -> Icons.Default.CreditCard
        TargetRecordType.MORTGAGE -> Icons.Default.HomeWork
        else -> Icons.AutoMirrored.Filled.ReceiptLong
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onFocusClick)
            .testTag("sprite_highlight_link_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = ctaLabel?.takeIf { it.isNotBlank() } ?: recordName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** 條件式資料缺口快速補齊卡。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GapFillQuickCard(
    prompt: SpriteGapFillPrompt,
    onSelectChoice: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_gap_fill_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
                Text(
                    text = prompt.question,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                prompt.quickChoices.forEachIndexed { idx, label ->
                    ExpressiveSelectChip(
                        label = label,
                        selected = false,
                        showCheckmark = false,
                        onClick = { onSelectChoice(idx) },
                        modifier = Modifier.testTag("sprite_gap_choice_$idx")
                    )
                }
            }
        }
    }
}
