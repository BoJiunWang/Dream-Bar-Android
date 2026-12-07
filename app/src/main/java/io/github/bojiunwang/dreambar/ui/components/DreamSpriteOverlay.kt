package io.github.bojiunwang.dreambar.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteUiState
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 圓夢小精靈可拖曳懸浮層與「一點即說深度財務泡泡框」（DreamSpriteOverlay）
 * 套用模式：Floating Edge-Snapping Overlay + Single-Whisper Speech Bubble
 *
 * 為什麼這樣設計（Why）：
 * 1. 保留自由拖曳與 Spring 貼邊懸浮手感，並自動避開頂部系統列、底部導覽列與新增 FAB。
 * 2. 依使用者期待完全移除聊天輸入框，點擊城堡小精靈即以可愛泡泡框呈現「一段深度財務解析悄悄話」；
 *    支援每日最多 10 句深度語錄收集與輪播（含上一句／下一句翻閱、1 鍵切換分析視角與選填月預算快設）。
 */
@Composable
fun DreamSpriteOverlay(
    uiState: DreamSpriteUiState,
    snapshot: SpriteLedgerSnapshot,
    enabled: Boolean,
    onSpriteTapped: () -> Unit,
    onCloseBubble: () -> Unit,
    onSelectLens: (SpriteInsightLens) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviousWhisper: () -> Unit,
    onNextCachedWhisper: () -> Unit,
    onRetryInsight: () -> Unit,
    onSaveMonthlyBudget: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    BackHandler(enabled = uiState.isExpanded) {
        onCloseBubble()
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val safeInsets = WindowInsets.safeDrawing

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val spriteSizeDp = 72.dp
        val edgePaddingDp = 10.dp

        val spriteSizePx = with(density) { spriteSizeDp.toPx() }
        val edgePaddingPx = with(density) { edgePaddingDp.toPx() }
        val topSafePx = safeInsets.getTop(density).toFloat() + with(density) { 64.dp.toPx() }
        val bottomSafePx = safeInsets.getBottom(density).toFloat() + with(density) { 156.dp.toPx() }

        val minX = edgePaddingPx
        val maxX = (constraints.maxWidth - spriteSizePx - edgePaddingPx).coerceAtLeast(minX)
        val minY = topSafePx
        val maxY = (constraints.maxHeight - spriteSizePx - bottomSafePx).coerceAtLeast(minY)

        val defaultX = maxX
        val defaultY = (maxY * 0.80f).coerceIn(minY, maxY)

        val offsetX = remember { Animatable(defaultX) }
        val offsetY = remember { Animatable(defaultY) }
        var initialized by remember { mutableStateOf(false) }

        LaunchedEffect(maxX, maxY) {
            if (!initialized) {
                offsetX.snapTo(defaultX)
                offsetY.snapTo(defaultY)
                initialized = true
            } else {
                val snappedX = if (offsetX.value < (minX + maxX) / 2f) minX else maxX
                offsetX.snapTo(snappedX.coerceIn(minX, maxX))
                offsetY.snapTo(offsetY.value.coerceIn(minY, maxY))
            }
        }

        // 展開時的柔焦背景遮罩（輕觸空白處即收合泡泡框；退場採 CapturedAnimatedVisibility 立即釋放子樹並播快照淡出）
        CapturedAnimatedVisibility(
            visible = uiState.isExpanded,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(150))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCloseBubble
                    )
            )
        }

        // 展開的小精靈深度財務解析「說話泡泡框」（無聊天輸入框，專注呈現一段有溫度的深度悄悄話）
        CapturedAnimatedVisibility(
            visible = uiState.isExpanded,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.86f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.90f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            DreamSpriteWhisperBubble(
                uiState = uiState,
                snapshot = snapshot,
                onClose = onCloseBubble,
                onSelectLens = onSelectLens,
                onAnalyzeClick = onAnalyzeClick,
                onPreviousWhisper = onPreviousWhisper,
                onNextCachedWhisper = onNextCachedWhisper,
                onRetry = onRetryInsight,
                onSaveMonthlyBudget = onSaveMonthlyBudget
            )
        }

        // 可自由拖曳並貼齊邊緣的童話城堡小精靈（泡泡展開時暫時淡出讓版面更清爽）
        CapturedAnimatedVisibility(
            visible = !uiState.isExpanded,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.82f),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.82f)
        ) {
            val spriteCd = stringResource(R.string.sprite_fab_cd)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = offsetX.value.roundToInt(),
                            y = offsetY.value.roundToInt()
                        )
                    }
                    .size(spriteSizeDp)
                    .shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    )
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f)
                    )
                    .pointerInput(minX, maxX, minY, maxY) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(minX, maxX))
                                    offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(minY, maxY))
                                }
                            },
                            onDragEnd = {
                                val targetX = if (offsetX.value + spriteSizePx / 2f < constraints.maxWidth / 2f) {
                                    minX
                                } else {
                                    maxX
                                }
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = targetX,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        )
                    }
                    .clickable(
                        role = Role.Button,
                        onClick = onSpriteTapped
                    )
                    .semantics { contentDescription = spriteCd }
                    .testTag("dream_sprite_floating_button"),
                contentAlignment = Alignment.Center
            ) {
                DreamSpriteMascot(
                    mood = uiState.mood,
                    size = 66.dp
                )
            }
        }
    }
}

@Composable
private fun DreamSpriteWhisperBubble(
    uiState: DreamSpriteUiState,
    snapshot: SpriteLedgerSnapshot,
    onClose: () -> Unit,
    onSelectLens: (SpriteInsightLens) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviousWhisper: () -> Unit,
    onNextCachedWhisper: () -> Unit,
    onRetry: () -> Unit,
    onSaveMonthlyBudget: (Long?) -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val scrollState = rememberScrollState()
    var showBudgetEditor by remember { mutableStateOf(false) }
    var budgetDraft by remember(snapshot.monthlyIncomeBudget) {
        mutableStateOf(snapshot.monthlyIncomeBudget?.toString().orEmpty())
    }

    // 新語錄開始或切換時自動捲回頂端好閱讀
    LaunchedEffect(uiState.currentWhisperIndex, uiState.isStreaming) {
        if (!uiState.isStreaming) {
            scrollState.scrollTo(0)
        }
    }

    val bubbleShape = RoundedCornerShape(
        topStart = 28.dp,
        topEnd = 28.dp,
        bottomStart = 28.dp,
        bottomEnd = 10.dp
    )

    Surface(
        shape = bubbleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 6.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(
            width = 1.2.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 500.dp)
            .testTag("dream_sprite_bubble_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            // 1. 頂部標題列：可愛城堡小精靈頭像 + 視角標籤 + 今日 10 句進度 + 關閉鍵
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DreamSpriteMascot(
                    mood = uiState.mood,
                    size = 52.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.sprite_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        // 今日 10 句語錄配額／輪播徽章
                        val displayIndex = if (uiState.isStreaming) {
                            (uiState.dailyGeneratedCount + 1).coerceAtMost(uiState.maxDailyCount)
                        } else if (uiState.dailyGeneratedCount == 0) {
                            0
                        } else {
                            (uiState.currentWhisperIndex + 1).coerceAtMost(uiState.dailyGeneratedCount)
                        }
                        val badgeLabel = if (uiState.isDailyLimitReached && !uiState.isStreaming) {
                            stringResource(R.string.sprite_daily_carousel_badge, displayIndex, uiState.maxDailyCount)
                        } else {
                            stringResource(R.string.sprite_daily_quota_badge, displayIndex, uiState.maxDailyCount)
                        }
                        ExpressiveBadge(
                            text = badgeLabel,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            horizontalPadding = 8.dp,
                            verticalPadding = 3.dp
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            uiState.isVerifyingSecurity -> stringResource(R.string.sprite_status_verifying_recaptcha)
                            uiState.isStreaming -> stringResource(R.string.sprite_status_thinking)
                            uiState.speechText.isBlank() -> stringResource(lensTitleRes(uiState.selectedLens))
                            else -> stringResource(lensTitleRes(uiState.activeLens))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("sprite_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2. 泡泡框核心：小精靈的一段深度財務分析悄悄話
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 112.dp, max = 280.dp)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    when {
                        uiState.errorMessage != null -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = uiState.errorMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                ExpressiveButton(
                                    onClick = onRetry,
                                    variant = ExpressiveButtonVariant.FILLED,
                                    size = ExpressiveButtonSize.SMALL,
                                    modifier = Modifier.testTag("sprite_retry_btn")
                                ) {
                                    Text(stringResource(R.string.sprite_retry))
                                }
                            }
                        }

                        uiState.isStreaming && uiState.speechText.isBlank() -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                SpriteThinkingDots()
                                Text(
                                    text = if (uiState.isVerifyingSecurity) {
                                        stringResource(R.string.sprite_verifying_recaptcha_hint)
                                    } else {
                                        stringResource(R.string.sprite_thinking_deep_hint)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        uiState.speechText.isBlank() -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sprite_ready_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.sprite_ready_desc),
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("sprite_ready_hint")
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = uiState.speechText,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("sprite_whisper_text")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. 四大深度剖析維度選項（先選好角度，按下「開始分析」才套用分析）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpriteInsightLens.entries.forEach { lens ->
                    val selected = uiState.selectedLens == lens
                    ExpressiveBadge(
                        text = stringResource(lensChipRes(lens)),
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = {
                            if (!uiState.isStreaming) {
                                onSelectLens(lens)
                            }
                        },
                        modifier = Modifier.testTag("sprite_lens_${lens.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(10.dp))

            // 4. 底部操作列：選填月預算徽章 + 已收藏上一句／下一句 + 再聽一段／輪播按鈕
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val income = snapshot.monthlyIncomeBudget
                val ratio = snapshot.monthlyBurdenRatioPercent
                val budgetBadgeText = if (income != null && ratio != null) {
                    stringResource(
                        R.string.sprite_budget_chip_set,
                        "NT$${numFmt.format(income)}",
                        String.format(Locale.US, "%.0f", ratio)
                    )
                } else {
                    stringResource(R.string.sprite_budget_chip_unset)
                }
                val budgetContainerColor = when {
                    ratio == null -> MaterialTheme.colorScheme.surfaceContainerHigh
                    ratio >= 50.0 -> MaterialTheme.semanticColors.almostDoneContainer
                    else -> MaterialTheme.semanticColors.paidOffContainer
                }
                val budgetContentColor = when {
                    ratio == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    ratio >= 50.0 -> MaterialTheme.semanticColors.onAlmostDoneContainer
                    else -> MaterialTheme.semanticColors.onPaidOffContainer
                }

                ExpressiveBadge(
                    text = budgetBadgeText,
                    containerColor = budgetContainerColor,
                    contentColor = budgetContentColor,
                    leadingIcon = Icons.Default.AccountBalanceWallet,
                    onClick = { showBudgetEditor = !showBudgetEditor },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("sprite_budget_chip")
                )

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (uiState.dailyGeneratedCount > 1) {
                        IconButton(
                            onClick = onPreviousWhisper,
                            enabled = uiState.canBrowsePrevious,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("sprite_prev_whisper_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.sprite_prev_whisper_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onNextCachedWhisper,
                            enabled = uiState.canBrowseNext,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("sprite_next_cached_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.sprite_next_whisper_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ExpressiveButton(
                        onClick = onAnalyzeClick,
                        enabled = !uiState.isStreaming,
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        modifier = Modifier.testTag("sprite_analyze_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                uiState.isDailyLimitReached -> stringResource(R.string.sprite_apply_rotate_btn)
                                uiState.hasPendingLensChange -> stringResource(R.string.sprite_apply_analyze_btn)
                                else -> stringResource(R.string.sprite_analyze_btn)
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 5. 選填月收入／預算快設折疊區（僅點擊預算徽章時展開）
            CapturedAnimatedVisibility(visible = showBudgetEditor) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveTextField(
                        value = budgetDraft,
                        onValueChange = { budgetDraft = it.filter { ch -> ch.isDigit() }.take(9) },
                        label = stringResource(R.string.sprite_budget_input_label),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sprite_budget_input")
                    )
                    ExpressiveButton(
                        onClick = {
                            onSaveMonthlyBudget(budgetDraft.toLongOrNull()?.takeIf { it > 0L })
                            showBudgetEditor = false
                        },
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        modifier = Modifier.testTag("sprite_budget_save_btn")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
    }
}

private fun lensChipRes(lens: SpriteInsightLens): Int = when (lens) {
    SpriteInsightLens.HOLISTIC_DEEP -> R.string.sprite_lens_holistic
    SpriteInsightLens.NECESSITY_CHECK -> R.string.sprite_lens_necessity
    SpriteInsightLens.PAYMENT_BURDEN -> R.string.sprite_lens_burden
    SpriteInsightLens.DREAM_PROGRESS -> R.string.sprite_lens_dream
}

private fun lensTitleRes(lens: SpriteInsightLens): Int = when (lens) {
    SpriteInsightLens.HOLISTIC_DEEP -> R.string.sprite_lens_holistic_title
    SpriteInsightLens.NECESSITY_CHECK -> R.string.sprite_lens_necessity_title
    SpriteInsightLens.PAYMENT_BURDEN -> R.string.sprite_lens_burden_title
    SpriteInsightLens.DREAM_PROGRESS -> R.string.sprite_lens_dream_title
}

@Composable
private fun SpriteThinkingDots() {
    val infinite = rememberInfiniteTransition(label = "sprite_thinking_dots")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "thinking_dot_phase"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(3) { idx ->
            val distance = kotlin.math.abs(phase - idx).coerceIn(0f, 1.5f)
            val alpha = (1f - distance * 0.52f).coerceIn(0.28f, 1f)
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.sprite_thinking_hint),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
