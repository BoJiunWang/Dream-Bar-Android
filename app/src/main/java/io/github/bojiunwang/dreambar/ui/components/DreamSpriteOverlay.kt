package io.github.bojiunwang.dreambar.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.FollowUpActionType
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpChip
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteMicroDecision
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteUiState
import io.github.bojiunwang.dreambar.ui.viewmodel.SpriteWhatIfMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 圓夢小精靈 2.0 可拖曳懸浮層與「結構化互動財務陪跑面板」（DreamSpriteOverlay）
 * 套用模式：Floating Edge-Snapping Overlay + Interactive Structured Companion Panel
 *
 * 為什麼這樣設計（Why）：
 * 1. 保留自由拖曳與 Spring 貼邊懸浮手感，並將既有泡泡框原地升級為可點擊、可聯動帳本卡片、
 *    可一鍵切換 6 種教練人設、支援二選一微決策、原生 Slider What-If 即時試算與缺口補齊的財務陪跑面板。
 * 2. 離線或 AI 失敗時仍可呈現本地確定性觸發摘要與互動試算沙盒，確保絕無空洞畫面。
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
    onSelectVoiceStyle: (SpriteVoiceStyle) -> Unit = {},
    onFollowUpChipClick: (SpriteFollowUpChip) -> Unit = {},
    onFocusRecord: (TargetRecordType, String) -> Unit = { _, _ -> },
    onMicroDecisionSelect: (SpriteMicroDecision, Boolean) -> Unit = { _, _ -> },
    onGapFillAnswer: (SpriteGapFillPrompt, Int) -> Unit = { _, _ -> },
    onWhatIfMortgagePrepayChange: (Long, PrepaymentStrategy) -> Unit = { _, _ -> },
    onWhatIfNewInstallmentChange: (Long, Int) -> Unit = { _, _ -> },
    onWhatIfConfirmAskAi: () -> Unit = {},
    onCloseWhatIfSandbox: () -> Unit = {},
    onResetAiLearning: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    BackHandler(enabled = uiState.isExpanded) {
        if (uiState.activeWhatIfMode != SpriteWhatIfMode.NONE) {
            onCloseWhatIfSandbox()
        } else {
            onCloseBubble()
        }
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
        val haptic = LocalHapticFeedback.current
        var startleNonce by remember { mutableIntStateOf(0) }
        var isStartled by remember { mutableStateOf(false) }

        LaunchedEffect(startleNonce) {
            if (startleNonce > 0) {
                isStartled = true
                delay(720L)
                isStartled = false
            }
        }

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

        // 展開時的柔焦背景遮罩（輕觸空白處即收合面板）
        CompatCapturedAnimatedVisibility(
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

        // 展開的小精靈 2.0 互動財務陪跑面板
        CompatCapturedAnimatedVisibility(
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
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            DreamSpriteWhisperBubble(
                uiState = uiState,
                snapshot = snapshot,
                isStartled = isStartled,
                onPokeHeaderMascot = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    startleNonce++
                },
                onClose = onCloseBubble,
                onSelectLens = onSelectLens,
                onAnalyzeClick = onAnalyzeClick,
                onPreviousWhisper = onPreviousWhisper,
                onNextCachedWhisper = onNextCachedWhisper,
                onRetry = onRetryInsight,
                onSaveMonthlyBudget = onSaveMonthlyBudget,
                onSelectVoiceStyle = onSelectVoiceStyle,
                onFollowUpChipClick = onFollowUpChipClick,
                onFocusRecord = onFocusRecord,
                onMicroDecisionSelect = onMicroDecisionSelect,
                onGapFillAnswer = onGapFillAnswer,
                onWhatIfMortgagePrepayChange = onWhatIfMortgagePrepayChange,
                onWhatIfNewInstallmentChange = onWhatIfNewInstallmentChange,
                onWhatIfConfirmAskAi = onWhatIfConfirmAskAi,
                onCloseWhatIfSandbox = onCloseWhatIfSandbox,
                onResetAiLearning = onResetAiLearning
            )
        }

        // 可自由拖曳並貼齊邊緣的童話城堡小精靈
        CompatCapturedAnimatedVisibility(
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
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            startleNonce++
                            onSpriteTapped()
                        }
                    )
                    .semantics { contentDescription = spriteCd }
                    .testTag("dream_sprite_floating_button"),
                contentAlignment = Alignment.Center
            ) {
                DreamSpriteMascot(
                    mood = uiState.mood,
                    size = 66.dp,
                    isStartled = isStartled
                )
            }
        }
    }
}

@Composable
private fun DreamSpriteWhisperBubble(
    uiState: DreamSpriteUiState,
    snapshot: SpriteLedgerSnapshot,
    isStartled: Boolean,
    onPokeHeaderMascot: () -> Unit,
    onClose: () -> Unit,
    onSelectLens: (SpriteInsightLens) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviousWhisper: () -> Unit,
    onNextCachedWhisper: () -> Unit,
    onRetry: () -> Unit,
    onSaveMonthlyBudget: (Long?) -> Unit,
    onSelectVoiceStyle: (SpriteVoiceStyle) -> Unit,
    onFollowUpChipClick: (SpriteFollowUpChip) -> Unit,
    onFocusRecord: (TargetRecordType, String) -> Unit,
    onMicroDecisionSelect: (SpriteMicroDecision, Boolean) -> Unit,
    onGapFillAnswer: (SpriteGapFillPrompt, Int) -> Unit,
    onWhatIfMortgagePrepayChange: (Long, PrepaymentStrategy) -> Unit,
    onWhatIfNewInstallmentChange: (Long, Int) -> Unit,
    onWhatIfConfirmAskAi: () -> Unit,
    onCloseWhatIfSandbox: () -> Unit,
    onResetAiLearning: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val scrollState = rememberScrollState()
    var showBudgetEditor by remember { mutableStateOf(false) }
    var showLearningDialog by remember { mutableStateOf(false) }
    var whatIfRevealNonce by remember { mutableIntStateOf(0) }
    var budgetDraft by remember(snapshot.monthlyIncomeBudget) {
        mutableStateOf(snapshot.monthlyIncomeBudget?.toString().orEmpty())
    }

    val bubbleScope = rememberCoroutineScope()

    LaunchedEffect(uiState.currentWhisperIndex, uiState.isStreaming) {
        if (uiState.isStreaming) {
            scrollState.animateScrollTo(0)
        } else {
            scrollState.scrollTo(0)
        }
    }

    // 點擊「模擬新增分期壓力／房貸提前還本試算／預覽繳完後月支出」展開試算沙盒時，
    // 自動平滑上拉捲動內容，讓整個 What-If 試算沙盒與確認按鈕完整呈現。
    LaunchedEffect(uiState.activeWhatIfMode, whatIfRevealNonce) {
        if (uiState.activeWhatIfMode != SpriteWhatIfMode.NONE) {
            withFrameNanos { }
            withFrameNanos { }
            scrollState.animateScrollTo(scrollState.maxValue)
            delay(120)
            if (scrollState.value < scrollState.maxValue) {
                scrollState.animateScrollTo(scrollState.maxValue)
            }
        }
    }

    val handleFollowUpChipClick: (SpriteFollowUpChip) -> Unit = { chip ->
        if (chip.actionType == FollowUpActionType.OPEN_WHAT_IF_NEW_ITEM ||
            chip.actionType == FollowUpActionType.OPEN_WHAT_IF_PREPAY ||
            chip.actionType == FollowUpActionType.PREVIEW_PAYOFF_CASHFLOW
        ) {
            whatIfRevealNonce++
        }
        onFollowUpChipClick(chip)
    }

    val handleWhatIfConfirmAskAi: () -> Unit = {
        // 點擊「請小精靈解讀這組試算」時立即平滑下拉回到頂部，露出思考動畫與對話回覆區
        bubbleScope.launch {
            scrollState.animateScrollTo(0)
        }
        onWhatIfConfirmAskAi()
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
            .widthIn(max = 520.dp)
            .testTag("dream_sprite_bubble_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // 1. 頂部標題列：可愛城堡小精靈頭像 + 配額徽章 + 學習歷程按鈕 + 關閉鍵
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 頂部小精靈頭像：剛被點開或再次戳它時都會彈跳驚嚇一下！
                val startleJumpY by animateFloatAsState(
                    targetValue = if (isStartled) -8f else 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioHighBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "header_sprite_startle_jump"
                )
                val startleTilt by animateFloatAsState(
                    targetValue = if (isStartled) -12f else 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioHighBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "header_sprite_startle_tilt"
                )
                val startleScale by animateFloatAsState(
                    targetValue = if (isStartled) 1.12f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioHighBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "header_sprite_startle_scale"
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            translationY = startleJumpY
                            rotationZ = startleTilt
                            scaleX = startleScale
                            scaleY = startleScale
                        }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onPokeHeaderMascot
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    DreamSpriteMascot(
                        mood = uiState.mood,
                        size = 48.dp,
                        isStartled = isStartled
                    )
                }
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

                // 學習記憶歷程檢視／重設入口按鈕
                IconButton(
                    onClick = { showLearningDialog = true },
                    modifier = Modifier.testTag("sprite_learning_memory_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = stringResource(R.string.sprite_learning_memory_cd),
                        tint = if (uiState.coachProfile.hasLearnedHistory) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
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

            Spacer(modifier = Modifier.height(8.dp))

            // 1B. 一鍵切換 6 種 AI 教練人設（含「毒舌醒腦」，今日已快取零 Token 秒切）
            CoachPersonaSwitcherRow(
                activeStyle = uiState.activeVoiceStyle,
                cachedStylesToday = uiState.cachedStylesToday,
                enabled = !uiState.isStreaming,
                onSelectStyle = onSelectVoiceStyle
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 2. 互動內容核心區：結構化金句＋鼓勵＋聯動卡片＋追問 Chips＋微決策＋缺口反問＋What-If 試算沙盒
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 380.dp)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when {
                            uiState.errorMessage != null -> {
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

                                // 若離線降級精算結果可用，仍於下方提供零幻覺本地精算卡片與互動試算
                                val offlineInsight = uiState.structuredInsight
                                if (uiState.isUsingOfflineFallback && offlineInsight != null) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    ExpressiveBadge(
                                        text = stringResource(R.string.sprite_offline_local_badge),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        leadingIcon = Icons.Default.OfflinePin
                                    )
                                    StructuredInsightBody(
                                        insight = offlineInsight,
                                        fallbackPlainText = offlineInsight.combinedPlainText,
                                        uiState = uiState,
                                        onFocusRecord = onFocusRecord,
                                        onFollowUpChipClick = handleFollowUpChipClick,
                                        onMicroDecisionSelect = onMicroDecisionSelect,
                                        onGapFillAnswer = onGapFillAnswer
                                    )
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

                            uiState.speechText.isBlank() && uiState.structuredInsight == null -> {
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
                                StructuredInsightBody(
                                    insight = uiState.structuredInsight,
                                    fallbackPlainText = uiState.speechText,
                                    uiState = uiState,
                                    onFocusRecord = onFocusRecord,
                                    onFollowUpChipClick = handleFollowUpChipClick,
                                    onMicroDecisionSelect = onMicroDecisionSelect,
                                    onGapFillAnswer = onGapFillAnswer
                                )
                            }
                        }

                        // 原生 Slider What-If 即時試算沙盒（點選追問晶片即展開，純本地即時精算）
                        val activeScenario = uiState.whatIfScenario
                        if (activeScenario != null && uiState.activeWhatIfMode != SpriteWhatIfMode.NONE) {
                            DreamSpriteWhatIfSandbox(
                                scenario = activeScenario,
                                isStreaming = uiState.isStreaming,
                                onMortgagePrepayChange = onWhatIfMortgagePrepayChange,
                                onNewInstallmentChange = onWhatIfNewInstallmentChange,
                                onConfirmAskAi = handleWhatIfConfirmAskAi,
                                onClose = onCloseWhatIfSandbox
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. 四大深度剖析維度選項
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

            // 4. 底部操作列：選填月預算徽章 + 已收藏上一句／下一句 + 開始分析／輪播按鈕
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

            // 5. 選填月收入／預算快設折疊區
            CompatCapturedAnimatedVisibility(visible = showBudgetEditor) {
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

    if (showLearningDialog) {
        CoachLearningDialog(
            profile = uiState.coachProfile,
            onResetLearning = onResetAiLearning,
            onDismiss = { showLearningDialog = false }
        )
    }
}

@Composable
private fun StructuredInsightBody(
    insight: StructuredSpriteInsight?,
    fallbackPlainText: String,
    uiState: DreamSpriteUiState,
    onFocusRecord: (TargetRecordType, String) -> Unit,
    onFollowUpChipClick: (SpriteFollowUpChip) -> Unit,
    onMicroDecisionSelect: (SpriteMicroDecision, Boolean) -> Unit,
    onGapFillAnswer: (SpriteGapFillPrompt, Int) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (insight != null && insight.headline.isNotBlank()) {
            Text(
                text = insight.headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("sprite_headline_text")
            )
            Text(
                text = insight.body,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("sprite_whisper_text")
            )
        } else {
            Text(
                text = fallbackPlainText,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("sprite_whisper_text")
            )
        }

        if (insight != null) {
            val highlightId = insight.highlightRecordId
            val highlightName = insight.highlightRecordName
            if (!highlightId.isNullOrBlank() && !highlightName.isNullOrBlank()) {
                HighlightedRecordLinkCard(
                    recordName = highlightName,
                    recordType = insight.highlightRecordType,
                    ctaLabel = insight.highlightCtaLabel,
                    onFocusClick = { onFocusRecord(insight.highlightRecordType, highlightId) }
                )
            }

            if (insight.followUpChips.isNotEmpty()) {
                FollowUpChipsSection(
                    chips = insight.followUpChips,
                    enabled = !uiState.isStreaming,
                    onChipClick = onFollowUpChipClick
                )
            }

            insight.microDecision?.let { decision ->
                MicroDecisionCard(
                    decision = decision,
                    selectedOptionKey = uiState.selectedDecisionOptionKey,
                    feedbackText = uiState.selectedDecisionFeedback,
                    onSelectOption = { isOptionA -> onMicroDecisionSelect(decision, isOptionA) }
                )
            }

            insight.gapFillPrompt?.let { gapPrompt ->
                GapFillQuickCard(
                    gapPrompt = gapPrompt,
                    onQuickChoiceClick = { idx -> onGapFillAnswer(gapPrompt, idx) }
                )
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
