package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.SpriteFollowUpGuard
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteChatMessage
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.LocalReducedMotion
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteUiState
import io.github.bojiunwang.dreambar.ui.viewmodel.SpriteWhatIfMode
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 圓夢小精靈可拖曳懸浮層與展開式多輪對話工作表（DreamSpriteOverlay）
 * 套用模式：Floating Mascot + Single `ExpressiveAdaptiveFormSheet` (In-Sheet `AnimatedContent`)
 *
 * 為什麼這樣設計（Why）：
 * 1. 將舊版固定 `height(320.dp)` 泡泡升級為共用 `ExpressiveAdaptiveFormSheet(fullBleedContent = true)`，
 *    搭配 `navigationBarsPadding()` + `imePadding()` 與 `isDirty` 草稿保護。
 * 2. 範圍選擇器（`DreamSpriteScopePickerPanel`）直接於同一個 Sheet 內透過 `AnimatedContent` 切換，
 *    避免三層 Modal 疊加；6 種語氣與當日紀錄切換器複用 M3 `DropdownMenuPopup`。
 * 3. 抽離無外層 Window 的 [DreamSpriteSheetContent]，供正式工作表、Robolectric 測試與雙語 `@Preview` 共用。
 */
@Composable
fun DreamSpriteOverlay(
    uiState: DreamSpriteUiState,
    enabled: Boolean,
    referenceYearMonth: YearMonth,
    minYearMonth: YearMonth,
    availableBanks: List<String>,
    onSpriteTapped: () -> Unit,
    onCloseSheet: () -> Unit,
    onOpenScopePicker: () -> Unit,
    onCloseScopePicker: () -> Unit,
    onScopePickerDirtyChange: (Boolean) -> Unit,
    onApplyScopeAndAnalyze: (SpriteAnalysisScope) -> Unit,
    onStartAnalysisClick: () -> Unit,
    onSelectThread: (String) -> Unit,
    onSelectVoiceStyle: (SpriteVoiceStyle) -> Unit,
    onComposerDraftChange: (String) -> Unit,
    onSendFollowUp: (String) -> Unit,
    onFocusRecord: (TargetRecordType, String) -> Unit,
    onGapFillAnswer: (SpriteGapFillPrompt, Int) -> Unit,
    onOpenIncomeSheet: () -> Unit,
    onOpenWhatIfSandbox: () -> Unit,
    onSelectWhatIfMode: (SpriteWhatIfMode) -> Unit,
    onWhatIfMortgagePrepayChange: (Long, PrepaymentStrategy) -> Unit,
    onWhatIfNewInstallmentChange: (Long, Int) -> Unit,
    onWhatIfConfirmAskAi: () -> Unit,
    onCloseWhatIfSandbox: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val safeInsets = WindowInsets.safeDrawing

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val spriteSizeDp = 72.dp
        val edgePaddingDp = 10.dp
        val spriteSizePx = with(density) { spriteSizeDp.toPx() }
        val edgePaddingPx = with(density) { edgePaddingDp.toPx() }
        val topSafePx = safeInsets.getTop(density).toFloat() + with(density) { 64.dp.toPx() }
        val bottomSafePx = safeInsets.getBottom(density).toFloat() + with(density) { 104.dp.toPx() }
        val maxXPx = (constraints.maxWidth.toFloat() - spriteSizePx - edgePaddingPx).coerceAtLeast(edgePaddingPx)
        val maxYPx = (constraints.maxHeight.toFloat() - spriteSizePx - bottomSafePx).coerceAtLeast(topSafePx)

        val offsetX = remember { Animatable(maxXPx) }
        val offsetY = remember { Animatable((maxYPx * 0.72f).coerceIn(topSafePx, maxYPx)) }

        LaunchedEffect(maxXPx, maxYPx) {
            offsetX.snapTo(offsetX.value.coerceIn(edgePaddingPx, maxXPx))
            offsetY.snapTo(offsetY.value.coerceIn(topSafePx, maxYPx))
        }

        val mascotCd = stringResource(R.string.sprite_mascot_cd)
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .size(spriteSizeDp)
                .pointerInput(maxXPx, maxYPx) {
                    detectDragGestures(
                        onDragEnd = {
                            val targetX = if (offsetX.value + spriteSizePx / 2f < constraints.maxWidth / 2f) {
                                edgePaddingPx
                            } else {
                                maxXPx
                            }
                            scope.launch {
                                offsetX.animateTo(targetX)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(edgePaddingPx, maxXPx))
                                offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(topSafePx, maxYPx))
                            }
                        }
                    )
                }
                .clickable(role = Role.Button, onClick = onSpriteTapped)
                .semantics { contentDescription = mascotCd }
                .testTag("dream_sprite_mascot"),
            contentAlignment = Alignment.Center
        ) {
            DreamSpriteMascot(
                mood = uiState.mood,
                size = spriteSizeDp
            )
        }
    }

    if (uiState.isSheetExpanded) {
        val reduceMotion = MaterialTheme.reducedMotion
        ExpressiveAdaptiveFormSheet(
            onDismiss = onCloseSheet,
            isDirty = uiState.isDirty,
            fullBleedContent = true,
            sheetHeightFraction = 0.88f,
            wideDialogHeight = 680.dp,
            sheetTestTag = "dream_sprite_sheet"
        ) { requestDismiss ->
            AnimatedContent(
                targetState = uiState.isScopePickerOpen,
                transitionSpec = {
                    if (reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn() togetherWith fadeOut()
                    }
                },
                label = "sprite_sheet_panel_switch",
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .navigationBarsPadding()
                    .imePadding()
            ) { showPicker ->
                if (showPicker) {
                    DreamSpriteScopePickerPanel(
                        initialScope = uiState.selectedScope,
                        referenceYearMonth = referenceYearMonth,
                        minYearMonth = minYearMonth,
                        availableBanks = availableBanks,
                        onDirtyChange = onScopePickerDirtyChange,
                        onBack = onCloseScopePicker,
                        onApplyScope = onApplyScopeAndAnalyze,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    DreamSpriteSheetContent(
                        uiState = uiState,
                        referenceYearMonth = referenceYearMonth,
                        onClose = requestDismiss,
                        onOpenScopePicker = onOpenScopePicker,
                        onStartAnalysisClick = onStartAnalysisClick,
                        onSelectThread = onSelectThread,
                        onSelectVoiceStyle = onSelectVoiceStyle,
                        onComposerDraftChange = onComposerDraftChange,
                        onSendFollowUp = onSendFollowUp,
                        onFocusRecord = onFocusRecord,
                        onGapFillAnswer = onGapFillAnswer,
                        onOpenIncomeSheet = onOpenIncomeSheet,
                        onOpenWhatIfSandbox = onOpenWhatIfSandbox,
                        onSelectWhatIfMode = onSelectWhatIfMode,
                        onWhatIfMortgagePrepayChange = onWhatIfMortgagePrepayChange,
                        onWhatIfNewInstallmentChange = onWhatIfNewInstallmentChange,
                        onWhatIfConfirmAskAi = onWhatIfConfirmAskAi,
                        onCloseWhatIfSandbox = onCloseWhatIfSandbox,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/**
 * 圓夢小精靈展開工作表的無 Window 內層內容（供正式 Sheet、UI 測試與靜態 `@Preview` 共用）。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DreamSpriteSheetContent(
    uiState: DreamSpriteUiState,
    referenceYearMonth: YearMonth,
    onClose: () -> Unit,
    onOpenScopePicker: () -> Unit,
    onStartAnalysisClick: () -> Unit,
    onSelectThread: (String) -> Unit,
    onSelectVoiceStyle: (SpriteVoiceStyle) -> Unit,
    onComposerDraftChange: (String) -> Unit,
    onSendFollowUp: (String) -> Unit,
    onFocusRecord: (TargetRecordType, String) -> Unit,
    onGapFillAnswer: (SpriteGapFillPrompt, Int) -> Unit,
    onOpenIncomeSheet: () -> Unit,
    onOpenWhatIfSandbox: () -> Unit,
    onSelectWhatIfMode: (SpriteWhatIfMode) -> Unit,
    onWhatIfMortgagePrepayChange: (Long, PrepaymentStrategy) -> Unit,
    onWhatIfNewInstallmentChange: (Long, Int) -> Unit,
    onWhatIfConfirmAskAi: () -> Unit,
    onCloseWhatIfSandbox: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeThread = uiState.activeThread
    val listState = rememberLazyListState()
    var showVoiceMenu by remember { mutableStateOf(false) }
    var showThreadMenu by remember { mutableStateOf(false) }

    val displayMode = activeThread?.scopeMode ?: uiState.selectedScope.scopeMode(referenceYearMonth)
    val scopePillText = formatScopePillLabel(uiState.selectedScope, referenceYearMonth)

    LaunchedEffect(uiState.activeThreadMessages.size, uiState.isStreaming) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("dream_sprite_sheet_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. 頂部標題列（小精靈頭像＋標題＋收折式 6 語氣下拉選單＋關閉）
        ExpressiveModalHeader(
            title = stringResource(R.string.sprite_sheet_title),
            subtitle = stringResource(spriteVoiceStyleLabelRes(uiState.selectedVoiceStyle)),
            onClose = onClose,
            leadingContent = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        DreamSpriteMascot(mood = uiState.mood, size = 34.dp)
                    }
                }
            },
            trailingActions = {
                Box {
                    ExpressiveIconButton(
                        onClick = { showVoiceMenu = true },
                        icon = Icons.Default.AutoAwesome,
                        contentDescription = stringResource(R.string.sprite_voice_menu_cd),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("sprite_voice_menu_btn")
                    )
                    DropdownMenuPopup(
                        expanded = showVoiceMenu,
                        onDismissRequest = { showVoiceMenu = false }
                    ) {
                        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                            SpriteVoiceStyle.entries.forEachIndexed { idx, style ->
                                val selected = style == uiState.selectedVoiceStyle
                                SelectableDropdownMenuItem(
                                    selected = selected,
                                    onClick = {
                                        showVoiceMenu = false
                                        onSelectVoiceStyle(style)
                                    },
                                    shapes = MenuDefaults.itemShape(idx, SpriteVoiceStyle.entries.size),
                                    text = { Text(stringResource(spriteVoiceStyleLabelRes(style))) },
                                    modifier = Modifier.testTag("sprite_voice_item_${style.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            },
            closeTestTag = "sprite_sheet_close_btn"
        )

        // 2. 單列 FlowRow 控制項：範圍膠囊＋每日額度徽章＋當日紀錄切換器
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onOpenScopePicker)
                    .testTag("sprite_scope_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = scopePillText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            val shouldAnnounceQuota = uiState.isDailyLimitReached || uiState.errorMessage != null
            ExpressiveBadge(
                text = stringResource(
                    R.string.sprite_quota_badge,
                    uiState.aiCallsUsedToday,
                    uiState.maxDailyCalls
                ),
                containerColor = if (uiState.isDailyLimitReached) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (uiState.isDailyLimitReached) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                horizontalPadding = 10.dp,
                verticalPadding = 6.dp,
                modifier = Modifier
                    .testTag("sprite_quota_badge")
                    .then(
                        if (shouldAnnounceQuota) {
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        } else {
                            Modifier
                        }
                    )
            )

            if (uiState.todayThreads.size >= 2) {
                val activeIdx = uiState.todayThreads.indexOfFirst { it.id == uiState.activeThreadId }
                    .coerceAtLeast(0) + 1
                Box {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clickable(role = Role.Button, onClick = { showThreadMenu = true })
                            .testTag("sprite_thread_switcher")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.sprite_thread_switcher_label,
                                    activeIdx,
                                    uiState.todayThreads.size
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    DropdownMenuPopup(
                        expanded = showThreadMenu,
                        onDismissRequest = { showThreadMenu = false }
                    ) {
                        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                            uiState.todayThreads.forEachIndexed { idx, thread ->
                                SelectableDropdownMenuItem(
                                    selected = thread.id == uiState.activeThreadId,
                                    onClick = {
                                        showThreadMenu = false
                                        onSelectThread(thread.id)
                                    },
                                    shapes = MenuDefaults.itemShape(idx, uiState.todayThreads.size),
                                    text = {
                                        Text(
                                            text = "${idx + 1}. ${formatLockedScopeLabel(thread.scope)}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("sprite_thread_option_$idx")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 彈性中段對話時間軸
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("sprite_chat_timeline"),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeThread != null) {
                item(key = "manifest") {
                    SpriteScopeManifestBar(
                        scopeLabel = formatLockedScopeLabel(activeThread.scope)
                    )
                }
            }

            if (uiState.isLedgerStale) {
                item(key = "stale_banner") {
                    SpriteStaleLedgerBanner(onRefreshWithLatest = onStartAnalysisClick)
                }
            }

            if (uiState.isEmptyScope) {
                item(key = "empty_scope") {
                    ExpressiveEmptyStateCard(
                        icon = Icons.Default.FilterList,
                        title = stringResource(R.string.sprite_empty_scope_title),
                        description = stringResource(R.string.sprite_empty_scope_message),
                        primaryActionText = stringResource(R.string.sprite_scope_picker_title),
                        onPrimaryAction = onOpenScopePicker,
                        modifier = Modifier.testTag("sprite_empty_scope_card")
                    )
                }
            } else {
                val rootInsight = activeThread?.rootInsight ?: uiState.lastOfflineFallbackInsight
                if (rootInsight != null) {
                    item(key = "turn_0") {
                        TurnZeroInsightCard(
                            insight = rootInsight,
                            canTapSuggestion = uiState.canSendFollowUp && activeThread != null,
                            showSuggestions = uiState.activeThreadMessages.isEmpty(),
                            onSuggestionClick = onSendFollowUp,
                            onFocusRecord = onFocusRecord,
                            onGapFillAnswer = onGapFillAnswer
                        )
                    }
                } else {
                    item(key = "start_card") {
                        ExpressiveCard(modifier = Modifier.testTag("sprite_start_analysis_card")) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.sprite_start_card_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.sprite_start_card_desc, scopePillText),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExpressiveButton(
                                        onClick = onStartAnalysisClick,
                                        enabled = !uiState.isStreaming && !uiState.isDailyLimitReached && uiState.spriteAiEnabled,
                                        variant = ExpressiveButtonVariant.FILLED,
                                        size = ExpressiveButtonSize.SMALL,
                                        hasStartIcon = true,
                                        modifier = Modifier.testTag("sprite_start_analysis_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.sprite_start_analysis_btn))
                                    }
                                    if (displayMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH) {
                                        ExpressiveButton(
                                            onClick = onOpenIncomeSheet,
                                            variant = ExpressiveButtonVariant.TONAL,
                                            size = ExpressiveButtonSize.SMALL,
                                            hasStartIcon = true,
                                            modifier = Modifier.testTag("sprite_income_shortcut_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AccountBalanceWallet,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(R.string.sprite_income_shortcut_btn))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 預設當月全帳單一 What-If 本地試算入口（即使 10/10 亦可操作本地試算）
                if (displayMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH) {
                    item(key = "whatif_entry") {
                        if (uiState.activeWhatIfMode == SpriteWhatIfMode.NONE) {
                            ExpressiveButton(
                                onClick = onOpenWhatIfSandbox,
                                variant = ExpressiveButtonVariant.OUTLINED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier.testTag("sprite_open_whatif_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.sprite_whatif_entry_btn))
                            }
                        } else if (uiState.whatIfScenario != null) {
                            DreamSpriteWhatIfSandbox(
                                scenario = uiState.whatIfScenario,
                                isStreaming = uiState.isStreaming,
                                availableModes = uiState.availableWhatIfModes,
                                selectedMode = uiState.activeWhatIfMode,
                                onSelectMode = onSelectWhatIfMode,
                                canAskAi = uiState.canAskAiFromWhatIf,
                                onMortgagePrepayChange = onWhatIfMortgagePrepayChange,
                                onNewInstallmentChange = onWhatIfNewInstallmentChange,
                                onConfirmAskAi = onWhatIfConfirmAskAi,
                                onClose = onCloseWhatIfSandbox
                            )
                        }
                    }
                }

                // Turn 1+ 對話訊息
                items(
                    items = uiState.activeThreadMessages,
                    key = { it.id }
                ) { msg ->
                    SpriteChatBubble(
                        message = msg,
                        onFocusRecord = onFocusRecord
                    )
                }

                // 最新回覆的建議追問 Chips
                val lastModelSuggestions = uiState.activeThreadMessages
                    .lastOrNull { it.role == SpriteChatRole.MODEL }
                    ?.suggestedFollowUps
                    .orEmpty()
                if (lastModelSuggestions.isNotEmpty() && !uiState.isStreaming) {
                    item(key = "latest_suggestions") {
                        SpriteSuggestedFollowUpsRow(
                            suggestions = lastModelSuggestions,
                            enabled = uiState.canSendFollowUp,
                            onSuggestionClick = onSendFollowUp
                        )
                    }
                }

                // 串流進行中指示
                if (uiState.isStreaming) {
                    item(key = "streaming") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LoadingIndicator(modifier = Modifier.size(22.dp))
                                Text(
                                    text = stringResource(
                                        if (uiState.isVerifyingSecurity) {
                                            R.string.sprite_status_verifying_recaptcha
                                        } else {
                                            R.string.sprite_thinking_status
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 錯誤與重試訊息（不覆蓋上方分析與歷史）
                val err = uiState.followUpError ?: uiState.errorMessage
                if (err != null && !uiState.isStreaming) {
                    item(key = "error_notice") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sprite_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = err.asString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.followUpError != null && uiState.composerDraft.isNotBlank() && uiState.canSendFollowUp) {
                                    ExpressiveButton(
                                        onClick = { onSendFollowUp(uiState.composerDraft) },
                                        variant = ExpressiveButtonVariant.TEXT,
                                        size = ExpressiveButtonSize.SMALL,
                                        modifier = Modifier.testTag("sprite_retry_followup_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. 達額度正向提示條
        if (uiState.isDailyLimitReached) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sprite_quota_reached_banner")
            ) {
                Text(
                    text = stringResource(R.string.sprite_quota_reached_notice, uiState.maxDailyCalls),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // 5. 固定底部追問輸入列（支援 1–3 行與 280 字防護）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveTextField(
                value = uiState.composerDraft,
                onValueChange = { next ->
                    onComposerDraftChange(next.take(SpriteFollowUpGuard.MAX_FOLLOW_UP_LENGTH))
                },
                placeholder = stringResource(R.string.sprite_composer_placeholder, scopePillText),
                singleLine = false,
                minLines = 1,
                maxLines = 3,
                enabled = uiState.canSendFollowUp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sprite_composer_input")
            )
            ExpressiveIconButton(
                onClick = { onSendFollowUp(uiState.composerDraft) },
                enabled = uiState.canSendFollowUp && uiState.composerDraft.isNotBlank(),
                icon = Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(R.string.sprite_composer_send_cd),
                style = ExpressiveIconButtonStyle.FILLED,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("sprite_composer_send_btn")
            )
        }
    }
}

@Composable
private fun TurnZeroInsightCard(
    insight: StructuredSpriteInsight,
    canTapSuggestion: Boolean,
    showSuggestions: Boolean,
    onSuggestionClick: (String) -> Unit,
    onFocusRecord: (TargetRecordType, String) -> Unit,
    onGapFillAnswer: (SpriteGapFillPrompt, Int) -> Unit
) {
    ExpressiveCard(modifier = Modifier.testTag("sprite_turn_zero_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = insight.headline,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = insight.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (insight.highlightRecordType == TargetRecordType.INSTALLMENT ||
                insight.highlightRecordType == TargetRecordType.MORTGAGE ||
                insight.highlightRecordType == TargetRecordType.DAILY_EXPENSE
            ) {
                HighlightedRecordLinkCard(
                    recordName = insight.highlightRecordName ?: insight.highlightCtaLabel.orEmpty(),
                    recordType = insight.highlightRecordType,
                    ctaLabel = insight.highlightCtaLabel,
                    onFocusClick = {
                        onFocusRecord(insight.highlightRecordType, insight.highlightRecordId.orEmpty())
                    }
                )
            }
            if (insight.gapFillPrompt != null) {
                GapFillQuickCard(
                    prompt = insight.gapFillPrompt,
                    onSelectChoice = { idx -> onGapFillAnswer(insight.gapFillPrompt, idx) }
                )
            }
            if (showSuggestions && insight.suggestedFollowUps.isNotEmpty()) {
                SpriteSuggestedFollowUpsRow(
                    suggestions = insight.suggestedFollowUps,
                    enabled = canTapSuggestion,
                    onSuggestionClick = onSuggestionClick
                )
            }
        }
    }
}

@Composable
private fun formatScopePillLabel(
    scope: SpriteAnalysisScope,
    referenceYearMonth: YearMonth
): String {
    val period = when {
        scope.startYearMonth == referenceYearMonth && scope.endYearMonth == referenceYearMonth ->
            stringResource(R.string.sprite_scope_preset_this_month)
        scope.isMultiMonth -> "${scope.startYearMonth}–${scope.endYearMonth}"
        else -> scope.startYearMonth.toString()
    }
    val bank = scope.canonicalBankName ?: stringResource(R.string.sprite_scope_bank_all)
    return "$period · $bank"
}

@Composable
private fun formatLockedScopeLabel(scope: SpriteAnalysisScope): String {
    val period = if (scope.isMultiMonth) {
        "${scope.startYearMonth}–${scope.endYearMonth}"
    } else {
        scope.startYearMonth.toString()
    }
    val bank = scope.canonicalBankName ?: stringResource(R.string.sprite_scope_bank_all)
    return "$period · $bank"
}

private fun previewSampleState(): DreamSpriteUiState {
    val ym = YearMonth.of(2026, 12)
    val thread = SpriteAnalysisThread(
        id = "thr_preview",
        dateKey = "2026-12-15",
        languageTag = "zh-TW",
        scope = SpriteAnalysisScope.defaultCurrentMonth(ym),
        scopeMode = SpriteScopeMode.DEFAULT_CURRENT_MONTH,
        scopeLabel = "2026-12 · ALL",
        scopeManifest = "Included: Dream Plan, Daily Pocket, Dream Nest, Charity · Excluded: Transfers",
        voiceStyle = SpriteVoiceStyle.WARM_HUMOR,
        ledgerFingerprint = "fp",
        digestSnapshot = "DIGEST",
        aliasLookup = emptyList(),
        rootInsight = StructuredSpriteInsight(
            headline = "本月現金流節奏穩健 ✨",
            body = "固定承諾 NT$18,000，日常小帳 NT$8,500，安心額度還剩餘充裕空間，可以放心一步步推進夢想計畫！",
            mood = SpriteMood.HAPPY,
            suggestedFollowUps = listOf("幫我拆解本月美食充電", "哪間銀行帳單佔比最高？")
        ),
        messages = listOf(
            SpriteChatMessage(
                id = "m1",
                turnIndex = 1,
                role = SpriteChatRole.USER,
                text = "幫我拆解本月美食充電為什麼比較高？"
            ),
            SpriteChatMessage(
                id = "m2",
                turnIndex = 1,
                role = SpriteChatRole.MODEL,
                text = "本月美食充電合計 NT$4,200（12 筆），主要集中在週末聚餐與咖啡充電。",
                suggestedFollowUps = listOf("那下週日均怎麼抓？")
            )
        )
    )
    return DreamSpriteUiState(
        isSheetExpanded = true,
        selectedScope = thread.scope,
        todayThreads = listOf(thread),
        activeThreadId = thread.id,
        aiCallsUsedToday = 2,
        maxDailyCalls = 10
    )
}

@Preview(name = "DreamSprite Sheet ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 760)
@Composable
internal fun DreamSpriteSheetContentZhPreview() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteSheetContent(
                uiState = previewSampleState().copy(isLedgerStale = true),
                referenceYearMonth = YearMonth.of(2026, 12),
                onClose = {},
                onOpenScopePicker = {},
                onStartAnalysisClick = {},
                onSelectThread = {},
                onSelectVoiceStyle = {},
                onComposerDraftChange = {},
                onSendFollowUp = {},
                onFocusRecord = { _, _ -> },
                onGapFillAnswer = { _, _ -> },
                onOpenIncomeSheet = {},
                onOpenWhatIfSandbox = {},
                onSelectWhatIfMode = {},
                onWhatIfMortgagePrepayChange = { _, _ -> },
                onWhatIfNewInstallmentChange = { _, _ -> },
                onWhatIfConfirmAskAi = {},
                onCloseWhatIfSandbox = {}
            )
        }
    }
}

@Preview(name = "DreamSprite Sheet Dark Stale", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 760)
@Composable
internal fun DreamSpriteSheetContentDarkStalePreview() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, language = AppLanguage.ZH_TW, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteSheetContent(
                uiState = previewSampleState().copy(isLedgerStale = true),
                referenceYearMonth = YearMonth.of(2026, 12),
                onClose = {},
                onOpenScopePicker = {},
                onStartAnalysisClick = {},
                onSelectThread = {},
                onSelectVoiceStyle = {},
                onComposerDraftChange = {},
                onSendFollowUp = {},
                onFocusRecord = { _, _ -> },
                onGapFillAnswer = { _, _ -> },
                onOpenIncomeSheet = {},
                onOpenWhatIfSandbox = {},
                onSelectWhatIfMode = {},
                onWhatIfMortgagePrepayChange = { _, _ -> },
                onWhatIfNewInstallmentChange = { _, _ -> },
                onWhatIfConfirmAskAi = {},
                onCloseWhatIfSandbox = {}
            )
        }
    }
}

@Preview(name = "DreamSprite Sheet EN", locale = "en", showBackground = true, widthDp = 412, heightDp = 760)
@Composable
internal fun DreamSpriteSheetContentEnPreview() {
    InstallmentLedgerTheme(language = AppLanguage.EN, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteSheetContent(
                uiState = previewSampleState(),
                referenceYearMonth = YearMonth.of(2026, 12),
                onClose = {},
                onOpenScopePicker = {},
                onStartAnalysisClick = {},
                onSelectThread = {},
                onSelectVoiceStyle = {},
                onComposerDraftChange = {},
                onSendFollowUp = {},
                onFocusRecord = { _, _ -> },
                onGapFillAnswer = { _, _ -> },
                onOpenIncomeSheet = {},
                onOpenWhatIfSandbox = {},
                onSelectWhatIfMode = {},
                onWhatIfMortgagePrepayChange = { _, _ -> },
                onWhatIfNewInstallmentChange = { _, _ -> },
                onWhatIfConfirmAskAi = {},
                onCloseWhatIfSandbox = {}
            )
        }
    }
}

@Preview(name = "DreamSprite Sheet 360dp", locale = "zh-rTW", showBackground = true, widthDp = 360, heightDp = 740)
@Composable
internal fun DreamSpriteSheetNarrowPreview() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteSheetContent(
                uiState = previewSampleState(),
                referenceYearMonth = YearMonth.of(2026, 12),
                onClose = {},
                onOpenScopePicker = {},
                onStartAnalysisClick = {},
                onSelectThread = {},
                onSelectVoiceStyle = {},
                onComposerDraftChange = {},
                onSendFollowUp = {},
                onFocusRecord = { _, _ -> },
                onGapFillAnswer = { _, _ -> },
                onOpenIncomeSheet = {},
                onOpenWhatIfSandbox = {},
                onSelectWhatIfMode = {},
                onWhatIfMortgagePrepayChange = { _, _ -> },
                onWhatIfNewInstallmentChange = { _, _ -> },
                onWhatIfConfirmAskAi = {},
                onCloseWhatIfSandbox = {}
            )
        }
    }
}

@Preview(name = "DreamSprite Sheet ReducedMotion", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 760)
@Composable
internal fun DreamSpriteSheetReducedMotionPreview() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
        CompositionLocalProvider(LocalReducedMotion provides true) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                DreamSpriteSheetContent(
                    uiState = previewSampleState(),
                    referenceYearMonth = YearMonth.of(2026, 12),
                    onClose = {},
                    onOpenScopePicker = {},
                    onStartAnalysisClick = {},
                    onSelectThread = {},
                    onSelectVoiceStyle = {},
                    onComposerDraftChange = {},
                    onSendFollowUp = {},
                    onFocusRecord = { _, _ -> },
                    onGapFillAnswer = { _, _ -> },
                    onOpenIncomeSheet = {},
                    onOpenWhatIfSandbox = {},
                    onSelectWhatIfMode = {},
                    onWhatIfMortgagePrepayChange = { _, _ -> },
                    onWhatIfNewInstallmentChange = { _, _ -> },
                    onWhatIfConfirmAskAi = {},
                    onCloseWhatIfSandbox = {}
                )
            }
        }
    }
}
