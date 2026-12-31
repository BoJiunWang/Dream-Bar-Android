package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.FollowUpActionType
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpChip
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteMicroDecision
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import kotlinx.coroutines.delay

/**
 * 檔案層級：UI / 圓夢小精靈 2.0 結構化互動元件群組（人設切換、卡片聯動、零打字追問、微決策、缺口反問）
 * 套用模式：Stateless Composite Pattern（State Hoisting + Material Design 3 Expressive）
 *
 * 為什麼這樣設計（Why）：
 * 將互動泡泡內的 5 大互動區塊拆為獨立無狀態 Composable，維持每個檔案精簡好讀、降低 Recomposition 範圍，
 * 並讓 `spriteVoiceStyleLabelRes` 可在互動面板與設定頁之間單一真相源共用。
 */

/**
 * 統一對應 6 種 AI 教練人設（含新增「毒舌醒腦」）的多語系標籤資源 ID。
 */
fun spriteVoiceStyleLabelRes(style: SpriteVoiceStyle): Int = when (style) {
    SpriteVoiceStyle.WARM_HUMOR -> R.string.sprite_style_warm_humor
    SpriteVoiceStyle.SHARP_REALIST -> R.string.sprite_style_sharp_realist
    SpriteVoiceStyle.FORMAL_ADVISOR -> R.string.sprite_style_formal
    SpriteVoiceStyle.BIBLE_WISDOM -> R.string.sprite_style_bible
    SpriteVoiceStyle.GENTLE_POETIC -> R.string.sprite_style_poetic
    SpriteVoiceStyle.CRISP_COACH -> R.string.sprite_style_coach
}

/**
 * 1. 頂部 6 種 AI 教練風格單選列（含「毒舌醒腦」）：
 *
 * 為什麼僅在目前選取項目顯示打勾，且不標記其他已快取風格（Why）：
 * 在 Material Design 3 中，`FilterChip` 的前置打勾圖示代表「已選取狀態」。若同時將今日已快取的未選取風格也
 * 加上打勾，視覺上會誤導使用者以為風格列是「複選」；因此嚴格採單選樣式與 `Role.RadioButton` 無障礙語意，
 * 僅目前選中的單一風格呈現高亮底色與打勾，點選其他風格時僅切換待套用選取狀態，等待按下「套用並分析」。
 */
@Composable
fun CoachPersonaSwitcherRow(
    selectedStyle: SpriteVoiceStyle,
    enabled: Boolean,
    onSelectStyle: (SpriteVoiceStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val currentMinTouch = LocalMinimumInteractiveComponentSize.current
        val compactMinTouch = if (currentMinTouch == Dp.Unspecified) {
            Dp.Unspecified
        } else {
            minOf(currentMinTouch, 36.dp)
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides compactMinTouch) {
            SpriteVoiceStyle.entries.forEach { style ->
                val selected = style == selectedStyle
                FilterChip(
                    selected = selected,
                    enabled = enabled,
                    onClick = {
                        if (!selected) {
                            onSelectStyle(style)
                        }
                    },
                    label = {
                        Text(
                            text = stringResource(spriteVoiceStyleLabelRes(style)),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    leadingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        }
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = enabled,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.tertiary
                    ),
                    modifier = Modifier
                        .semantics { role = Role.RadioButton }
                        .testTag("sprite_persona_${style.name.lowercase()}")
                )
            }
        }
    }
}

/**
 * 2. AI 建議聚焦之分期／房貸／日常小帳聯動跳轉卡（點擊即收合泡泡、切換分頁並自動捲動高亮卡片）。
 */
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
        TargetRecordType.MORTGAGE -> Icons.Default.HomeWork
        TargetRecordType.DAILY_EXPENSE -> Icons.AutoMirrored.Filled.ReceiptLong
        else -> Icons.Default.CreditCard
    }
    val typeLabel = when (recordType) {
        TargetRecordType.MORTGAGE -> stringResource(R.string.sprite_highlight_mortgage_tag)
        TargetRecordType.DAILY_EXPENSE -> stringResource(R.string.sprite_highlight_daily_expense_tag)
        else -> stringResource(R.string.sprite_highlight_installment_tag)
    }

    // 使用實心 primaryContainer 搭配 onPrimaryContainer，避免深色動態配色（Dynamic Color）加透明度後拉低文字對比度
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onFocusClick)
            .testTag("sprite_highlight_record_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
                Text(
                    text = recordName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = ctaLabel?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.sprite_highlight_jump_cta),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = stringResource(R.string.sprite_highlight_jump_cta),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * 3. 零打字上下文互動追問 Chips（2~3 顆，可聯動帳本、展開 What-If 滑桿或切下一個剖析角度）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowUpChipsSection(
    chips: List<SpriteFollowUpChip>,
    enabled: Boolean,
    onChipClick: (SpriteFollowUpChip) -> Unit,
    modifier: Modifier = Modifier
) {
    if (chips.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        chips.forEachIndexed { idx, chip ->
            val leadingIcon = when (chip.actionType) {
                FollowUpActionType.FOCUS_RECORD -> Icons.AutoMirrored.Filled.ArrowForward
                FollowUpActionType.OPEN_DAILY_EXPENSES -> Icons.AutoMirrored.Filled.ReceiptLong
                FollowUpActionType.PREVIEW_PAYOFF_CASHFLOW -> Icons.Default.Savings
                FollowUpActionType.OPEN_WHAT_IF_PREPAY -> Icons.Default.Bolt
                FollowUpActionType.OPEN_WHAT_IF_NEW_ITEM -> Icons.Default.Calculate
                FollowUpActionType.ASK_NEXT_ANGLE -> Icons.Default.AutoAwesome
            }
            ExpressiveBadge(
                text = chip.label,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                leadingIcon = leadingIcon,
                horizontalPadding = 12.dp,
                verticalPadding = 8.dp,
                onClick = {
                    if (enabled) onChipClick(chip)
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 38.dp)
                    .testTag("sprite_followup_chip_$idx")
            )
        }
    }
}

/**
 * 4. 二選一輕量微決策問答卡（點擊後立即呈現專屬回饋，並記錄到學習歷程供後續陪跑參考）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MicroDecisionCard(
    decision: SpriteMicroDecision,
    selectedOptionKey: String?,
    feedbackText: String?,
    onSelectOption: (isOptionA: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
            .testTag("sprite_micro_decision_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.sprite_micro_decision_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = decision.prompt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 採用等寬單行垂直堆疊選項按鈕，避免並排窄欄造成一個 1 行、一個 2 行的高度落差與不協調感
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isDecisionLocked = selectedOptionKey != null
                val selectedA = selectedOptionKey == decision.optionAKey
                val selectedB = selectedOptionKey == decision.optionBKey
                MicroDecisionOptionButton(
                    badgeText = "A",
                    label = decision.optionALabel,
                    selected = selectedA,
                    enabled = !isDecisionLocked || selectedA,
                    onClick = { if (!isDecisionLocked) onSelectOption(true) },
                    testTag = "sprite_decision_option_a"
                )
                MicroDecisionOptionButton(
                    badgeText = "B",
                    label = decision.optionBLabel,
                    selected = selectedB,
                    enabled = !isDecisionLocked || selectedB,
                    onClick = { if (!isDecisionLocked) onSelectOption(false) },
                    testTag = "sprite_decision_option_b"
                )
            }

            if (!feedbackText.isNullOrBlank()) {
                // 使用原生 BringIntoViewRequester，在選取財務微決策並展開回饋卡片時自動上移捲動內容，
                // 搭配等待 M3 Expressive 彈簧高度展開完成，確保整段回饋訊息與底部留白完整露在可視區內。
                val feedbackBringIntoViewRequester = remember { BringIntoViewRequester() }
                val density = LocalDensity.current
                val extraBottomPx = with(density) { 14.dp.toPx() }
                var feedbackSize by remember { mutableStateOf(IntSize.Zero) }

                LaunchedEffect(selectedOptionKey, feedbackText) {
                    suspend fun requestFullFeedbackVisible() {
                        if (feedbackSize.height > 0) {
                            feedbackBringIntoViewRequester.bringIntoView(
                                Rect(
                                    left = 0f,
                                    top = 0f,
                                    right = feedbackSize.width.toFloat(),
                                    bottom = feedbackSize.height.toFloat() + extraBottomPx
                                )
                            )
                        } else {
                            feedbackBringIntoViewRequester.bringIntoView()
                        }
                    }
                    withFrameNanos { }
                    requestFullFeedbackVisible()
                    delay(180)
                    requestFullFeedbackVisible()
                    delay(240)
                    requestFullFeedbackVisible()
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.semanticColors.paidOffContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { feedbackSize = it }
                        .bringIntoViewRequester(feedbackBringIntoViewRequester)
                        .testTag("sprite_decision_feedback")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = feedbackText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.semanticColors.onPaidOffContainer
                        )
                        Text(
                            text = stringResource(R.string.sprite_decision_learned_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.semanticColors.onPaidOffContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MicroDecisionOptionButton(
    badgeText: String,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    ExpressiveButton(
        onClick = onClick,
        enabled = enabled,
        variant = if (selected) ExpressiveButtonVariant.FILLED else ExpressiveButtonVariant.TONAL,
        size = ExpressiveButtonSize.SMALL,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                },
                modifier = Modifier.size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * 5. Phase 3 主動反問缺口單選收集卡（例如補齊房貸綁約期或分期是否真 0 利率，一鍵寫回帳本）。
 *
 * 為什麼改用 surfaceContainerHigh + onSurface + secondaryContainer 選項膠囊（Why）：
 * 在 Android 16+ 動態深色配色（Dynamic Dark Color）中，`tertiaryContainer` 可能為高亮度色階並搭配深色
 * `onTertiaryContainer`，若對容器加上透明度（alpha）疊在深色背景上，會混出渾濁的中明度底色並造成深色字
 * 嚴重低對比，內部 `surfaceContainerLowest` 膠囊也會顯得過黑突兀。改與上方 `MicroDecisionCard` 一致採
 * `surfaceContainerHigh` 搭配 `tertiary` 點綴標題與柔和邊框、`onSurface` 正文及 `secondaryContainer`
 * 選項按鈕，無論深淺色或動態配色皆能維持高對比與視覺一致。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GapFillQuickCard(
    gapPrompt: SpriteGapFillPrompt,
    onQuickChoiceClick: (choiceIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (gapPrompt.quickChoices.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_gap_fill_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.sprite_gap_fill_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Text(
                text = gapPrompt.question,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                gapPrompt.quickChoices.forEachIndexed { idx, choice ->
                    ExpressiveBadge(
                        text = choice,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onQuickChoiceClick(idx) },
                        modifier = Modifier.testTag("sprite_gap_choice_$idx")
                    )
                }
            }
        }
    }
}
