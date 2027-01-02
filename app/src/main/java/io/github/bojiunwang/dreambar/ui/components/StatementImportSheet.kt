package io.github.bojiunwang.dreambar.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAnalyzeStage
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementPdfPagePreview
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular

/**
 * 檔案層級：UI / AI 辨識 PDF 信用卡帳單全螢幕精靈視窗（M3 Expressive）
 * 套用模式：Composite Pattern + Stateless Stepper Sheet + Predictive Back Handling
 * 原生 API：Jetpack Compose Full-Screen Dialog、OutlinedSecureTextField、LoadingIndicator、WindowInsets.safeDrawing
 *
 * 為什麼這樣設計（Why）：
 * 1. PDF 選頁網格與審核微調清單都包含密集的直向捲動與輸入欄位，採用全螢幕 Edge-to-Edge Dialog
 *    能徹底避免 ModalBottomSheet 拖曳手勢與清單捲動互相搶奪，並在高階螢幕上以 `widthIn(max = 840.dp)` 優雅置中。
 * 2. 所有狀態皆由外部 [StatementImportSessionState] 單向驅動，搭配 `BackHandler` 支援從審核頁或解析中
 *    無痛退回選頁步驟而不需重輸 PDF 密碼。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatementImportSheet(
    sessionState: StatementImportSessionState,
    existingBanks: List<BankSetting>,
    existingAccounts: List<BookkeepingAccount> = emptyList(),
    existingCharities: List<CharityDonation> = emptyList(),
    existingMortgages: List<MortgageLoan> = emptyList(),
    customDailyCategories: List<String>,
    customSubcategories: Map<String, List<String>> = emptyMap(),
    customInstallmentCategories: List<String>,
    allUsedTags: List<String> = emptyList(),
    isEnglish: Boolean,
    onPickAnotherPdf: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onTogglePageSelection: (Int) -> Unit,
    onToggleSelectAllPages: () -> Unit,
    onAnalyzeSelectedPages: () -> Unit,
    onReturnToPageSelection: () -> Unit,
    onUpdateBankResolution: ((StatementBankResolution) -> StatementBankResolution) -> Unit,
    onSelectCreditCard: ((BookkeepingAccount) -> Unit)? = null,
    onUpdateBillingCycle: (String) -> Unit = {},
    onUpdateSettlementStatus: (StatementSettlementStatus) -> Unit = {},
    onUpdateReviewItem: (String, (ReviewableStatementItem) -> ReviewableStatementItem) -> Unit,
    onSwitchItemDestination: (String, StatementTargetDestination) -> Unit,
    onForgetItemRule: (String) -> Unit = {},
    onConfirmCommit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (sessionState is StatementImportSessionState.Idle) return

    val canStepBackToPages = sessionState is StatementImportSessionState.ReviewReady ||
        sessionState is StatementImportSessionState.Analyzing ||
        (sessionState is StatementImportSessionState.Error && sessionState.canReturnToPageSelection)

    val handleNavigationBack: () -> Unit = {
        when {
            sessionState is StatementImportSessionState.Importing -> Unit
            canStepBackToPages -> onReturnToPageSelection()
            else -> onDismiss()
        }
    }

    // 採真全螢幕 Edge-to-Edge Dialog（decorFitsSystemWindows = false，零系統灰遮罩）：
    // 讓無論由桌面開啟或自 Gmail 等外部 App 分享（ACTION_SEND）啟動時，系統列與軟鍵盤 Insets 皆由下方
    // Scaffold(WindowInsets.safeDrawing) 單一真相源統一處理，徹底避免雙重 IME 推擠把清單壓扁。
    Dialog(
        onDismissRequest = {
            if (sessionState !is StatementImportSessionState.Importing) {
                onDismiss()
            }
        },
        properties = rememberExpressiveDialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            blurBehindRadius = 0.dp,
            blurredScrimAlpha = 0f,
            fallbackScrimAlpha = 0f
        )
    ) {
        val dialogView = LocalView.current
        val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                val controller = WindowCompat.getInsetsController(dialogWindow, dialogView)
                controller.isAppearanceLightStatusBars = isLightSurface
                controller.isAppearanceLightNavigationBars = isLightSurface
            }
        }

        BackHandler(enabled = sessionState !is StatementImportSessionState.Importing) {
            handleNavigationBack()
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("statement_import_sheet"),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        val titleRes = when (sessionState) {
                            is StatementImportSessionState.PasswordRequired -> R.string.statement_step_unlock_title
                            is StatementImportSessionState.PageSelection -> R.string.statement_step_pages_title
                            is StatementImportSessionState.Analyzing -> R.string.statement_step_analyzing_title
                            is StatementImportSessionState.ReviewReady -> R.string.statement_step_review_title
                            is StatementImportSessionState.Importing -> R.string.statement_step_importing_title
                            else -> R.string.statement_import_title
                        }
                        Column {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when (sessionState) {
                                is StatementImportSessionState.PasswordRequired -> sessionState.fileName
                                is StatementImportSessionState.PageSelection -> sessionState.fileName
                                is StatementImportSessionState.Analyzing -> sessionState.fileName
                                is StatementImportSessionState.ReviewReady -> sessionState.fileName
                                is StatementImportSessionState.Importing -> sessionState.fileName
                                is StatementImportSessionState.Error -> sessionState.fileName
                                is StatementImportSessionState.LoadingDocument -> sessionState.fileName
                                StatementImportSessionState.Idle -> null
                            }
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        ExpressiveIconButton(
                            onClick = handleNavigationBack,
                            enabled = sessionState !is StatementImportSessionState.Importing,
                            icon = if (canStepBackToPages) {
                                Icons.AutoMirrored.Filled.ArrowBack
                            } else {
                                Icons.Default.Close
                            },
                            contentDescription = stringResource(
                                if (canStepBackToPages) R.string.statement_action_back_pages else R.string.action_close
                            ),
                            style = ExpressiveIconButtonStyle.STANDARD,
                            modifier = Modifier.testTag("statement_import_nav_btn")
                        )
                    },
                    actions = {
                        if (sessionState is StatementImportSessionState.PageSelection ||
                            sessionState is StatementImportSessionState.PasswordRequired
                        ) {
                            ExpressiveIconButton(
                                onClick = onPickAnotherPdf,
                                icon = Icons.Default.FolderOpen,
                                contentDescription = stringResource(R.string.statement_action_pick_another_pdf),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier.testTag("statement_pick_another_btn")
                            )
                        }
                        if (canStepBackToPages) {
                            ExpressiveIconButton(
                                onClick = onDismiss,
                                icon = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_close),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier.testTag("statement_close_btn")
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { innerPadding ->
            // WindowInsets.safeDrawing 已內含 IME（鍵盤）高度並由 innerPadding 單次套用，
            // 這裡改呼叫 consumeWindowInsets(innerPadding) 且絕不再疊加 imePadding()，
            // 避免展開軟鍵盤時產生雙倍鍵盤留白並把審核清單擠壓到頂部。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                val stageEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedContent(
                    targetState = sessionState,
                    contentKey = { it::class },
                    transitionSpec = {
                        fadeIn(stageEffectsSpec) togetherWith fadeOut(stageEffectsSpec)
                    },
                    label = "statement_import_stage"
                ) { state ->
                    when (state) {
                        StatementImportSessionState.Idle -> Unit

                        is StatementImportSessionState.LoadingDocument -> StatementBusyStage(
                            title = stringResource(R.string.statement_loading_pdf_title),
                            subtitle = stringResource(R.string.statement_loading_pdf_desc),
                            badgeText = null,
                            cancelLabel = null,
                            onCancel = null
                        )

                        is StatementImportSessionState.PasswordRequired -> StatementPasswordStage(
                            state = state,
                            onSubmitPassword = onSubmitPassword,
                            onPickAnotherPdf = onPickAnotherPdf
                        )

                        is StatementImportSessionState.PageSelection -> StatementPageSelectionStage(
                            state = state,
                            onTogglePage = onTogglePageSelection,
                            onToggleSelectAll = onToggleSelectAllPages,
                            onAnalyze = onAnalyzeSelectedPages
                        )

                        is StatementImportSessionState.Analyzing -> {
                            val stageText = when (state.stage) {
                                StatementAnalyzeStage.RENDERING_PAGES ->
                                    stringResource(R.string.statement_analyzing_rendering)
                                StatementAnalyzeStage.CALLING_AI ->
                                    stringResource(R.string.statement_analyzing_ai)
                                StatementAnalyzeStage.RECONCILING_LEDGER ->
                                    stringResource(R.string.statement_analyzing_reconciling)
                            }
                            val pagesLabel = state.selectedPages
                                .sorted()
                                .joinToString(", ") { (it + 1).toString() }
                            StatementBusyStage(
                                title = stringResource(R.string.statement_analyzing_headline),
                                subtitle = stageText,
                                badgeText = stringResource(R.string.statement_analyzing_pages_badge, pagesLabel),
                                cancelLabel = stringResource(R.string.statement_action_cancel_and_repick),
                                onCancel = onReturnToPageSelection
                            )
                        }

                        is StatementImportSessionState.ReviewReady -> StatementReviewContent(
                            state = state,
                            existingBanks = existingBanks,
                            existingAccounts = existingAccounts,
                            existingCharities = existingCharities,
                            existingMortgages = existingMortgages,
                            customDailyCategories = customDailyCategories,
                            customSubcategories = customSubcategories,
                            customInstallmentCategories = customInstallmentCategories,
                            allUsedTags = allUsedTags,
                            isEnglish = isEnglish,
                            onUpdateBankResolution = onUpdateBankResolution,
                            onSelectCreditCard = onSelectCreditCard,
                            onUpdateBillingCycle = onUpdateBillingCycle,
                            onUpdateSettlementStatus = onUpdateSettlementStatus,
                            onUpdateReviewItem = onUpdateReviewItem,
                            onSwitchItemDestination = onSwitchItemDestination,
                            onForgetItemRule = onForgetItemRule,
                            onConfirmCommit = onConfirmCommit
                        )

                        is StatementImportSessionState.Importing -> StatementBusyStage(
                            title = stringResource(R.string.statement_importing_headline),
                            subtitle = stringResource(R.string.statement_importing_desc),
                            badgeText = null,
                            cancelLabel = null,
                            onCancel = null
                        )

                        is StatementImportSessionState.Error -> StatementErrorStage(
                            state = state,
                            onReturnToPageSelection = onReturnToPageSelection,
                            onRetryAnalyze = onAnalyzeSelectedPages,
                            onPickAnotherPdf = onPickAnotherPdf
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatementPasswordStage(
    state: StatementImportSessionState.PasswordRequired,
    onSubmitPassword: (String) -> Unit,
    onPickAnotherPdf: () -> Unit
) {
    val passwordState = rememberTextFieldState()
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.statement_password_headline),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.statement_password_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            OutlinedSecureTextField(
                state = passwordState,
                label = { Text(stringResource(R.string.statement_password_input_label)) },
                placeholder = { Text(stringResource(R.string.statement_password_input_hint)) },
                textObfuscationMode = if (showPassword) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                isError = state.isWrongPassword,
                supportingText = if (state.isWrongPassword) {
                    {
                        Text(
                            text = stringResource(R.string.statement_password_wrong_error),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else null,
                trailingIcon = {
                    ExpressiveIconButton(
                        onClick = { showPassword = !showPassword },
                        icon = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = stringResource(
                            if (showPassword) R.string.statement_password_hide_cd else R.string.statement_password_show_cd
                        ),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("statement_password_visibility_btn")
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                onKeyboardAction = {
                    val pwd = passwordState.text.toString()
                    if (pwd.isNotBlank() && !state.isUnlocking) {
                        onSubmitPassword(pwd)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("statement_password_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.statement_password_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            ExpressiveButton(
                onClick = { onSubmitPassword(passwordState.text.toString()) },
                enabled = passwordState.text.isNotBlank() && !state.isUnlocking,
                size = ExpressiveButtonSize.MEDIUM,
                hasStartIcon = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("statement_unlock_button")
            ) {
                if (state.isUnlocking) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                } else {
                    Icon(
                        imageVector = Icons.Default.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(ExpressiveButtonSize.MEDIUM.iconSize())
                    )
                }
                Spacer(modifier = Modifier.width(ExpressiveButtonSize.MEDIUM.iconSpacing()))
                Text(stringResource(R.string.statement_action_unlock))
            }
        }

        ExpressiveButton(
            onClick = onPickAnotherPdf,
            variant = ExpressiveButtonVariant.TEXT,
            hasStartIcon = true,
            modifier = Modifier.testTag("statement_password_repick_btn")
        ) {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
            )
            Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
            Text(stringResource(R.string.statement_action_pick_another_pdf))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatementPageSelectionStage(
    state: StatementImportSessionState.PageSelection,
    onTogglePage: (Int) -> Unit,
    onToggleSelectAll: () -> Unit,
    onAnalyze: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val maxSelectable = minOf(state.pageCount, StatementReconciliationEngine.MAX_SELECTABLE_PAGES)
    val allCapSelected = state.selectedPages.size >= maxSelectable
    val isLimitReached = state.pageCount > StatementReconciliationEngine.MAX_SELECTABLE_PAGES &&
        state.selectedPages.size >= StatementReconciliationEngine.MAX_SELECTABLE_PAGES

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 頂部提示與快速全選列（平板與大螢幕置中限寬，底部行動列維持滿寬）
        ExpressiveSurfacePanel(
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            R.string.statement_pages_selected_count_fmt,
                            state.selectedPages.size,
                            state.pageCount
                        ),
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(
                            if (isLimitReached) {
                                R.string.statement_pages_limit_reached_hint
                            } else {
                                R.string.statement_pages_limit_hint
                            },
                            StatementReconciliationEngine.MAX_SELECTABLE_PAGES
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isLimitReached) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = onToggleSelectAll,
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.EXTRA_SMALL,
                    modifier = Modifier.testTag("statement_pages_toggle_all_btn")
                ) {
                    Text(
                        text = stringResource(
                            if (allCapSelected) R.string.statement_action_clear_pages else R.string.statement_action_select_all_pages
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 多頁縮圖複選網格
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .testTag("statement_page_grid"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.thumbnails, key = { it.pageIndex }) { preview ->
                val isSelected = preview.pageIndex in state.selectedPages
                val isMaxReached = !isSelected &&
                    state.selectedPages.size >= StatementReconciliationEngine.MAX_SELECTABLE_PAGES
                StatementPageThumbnailCard(
                    preview = preview,
                    selected = isSelected,
                    disabledByLimit = isMaxReached,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePage(preview.pageIndex)
                    }
                )
            }
        }

        // 底部固定分析行動列（背景滿寬、內部按鈕群組與列表同寬置中）
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    ExpressiveButton(
                        onClick = onAnalyze,
                        enabled = state.selectedPages.isNotEmpty(),
                        size = ExpressiveButtonSize.MEDIUM,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("statement_start_ai_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(ExpressiveButtonSize.MEDIUM.iconSize())
                        )
                        Spacer(modifier = Modifier.width(ExpressiveButtonSize.MEDIUM.iconSpacing()))
                        Text(
                            text = stringResource(
                                R.string.statement_action_analyze_pages_fmt,
                                state.selectedPages.size
                            ),
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatementPageThumbnailCard(
    preview: StatementPdfPagePreview,
    selected: Boolean,
    disabledByLimit: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(if (selected) 2.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            // 達選頁上限時降低透明度清楚傳達不可點狀態，並改用 toggleable 讓 TalkBack 宣告勾選狀態
            .graphicsLayer { alpha = if (disabledByLimit) 0.48f else 1f }
            .clip(MaterialTheme.shapes.large)
            .toggleable(
                value = selected,
                enabled = !disabledByLimit,
                role = Role.Checkbox,
                onValueChange = { onClick() }
            )
            .testTag("statement_page_card_${preview.pageNumber}")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium
                    ),
                contentAlignment = Alignment.Center
            ) {
                val bmp = preview.thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.statement_page_cd_fmt, preview.pageNumber),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = stringResource(R.string.statement_page_cd_fmt, preview.pageNumber),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                }

                // 右上角選中狀態勾選徽章
                Surface(
                    shape = CircleShape,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    },
                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.statement_page_label_fmt, preview.pageNumber),
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (selected) {
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_page_selected_tag),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 7.dp,
                        verticalPadding = 2.dp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatementBusyStage(
    title: String,
    subtitle: String,
    badgeText: String?,
    cancelLabel: String?,
    onCancel: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 480.dp)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LoadingIndicator(modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!badgeText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            ExpressiveBadge(
                text = badgeText,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                leadingIcon = Icons.Default.AutoAwesome
            )
        }
        if (!cancelLabel.isNullOrBlank() && onCancel != null) {
            Spacer(modifier = Modifier.height(24.dp))
            ExpressiveButton(
                onClick = onCancel,
                variant = ExpressiveButtonVariant.OUTLINED,
                modifier = Modifier.testTag("statement_cancel_analyze_btn")
            ) {
                Text(cancelLabel)
            }
        }
    }
}

@Composable
private fun StatementErrorStage(
    state: StatementImportSessionState.Error,
    onReturnToPageSelection: () -> Unit,
    onRetryAnalyze: () -> Unit,
    onPickAnotherPdf: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = if (state.isEmptyResult) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (state.isEmptyResult) Icons.Default.Description else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (state.isEmptyResult) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(
                if (state.isEmptyResult) R.string.statement_empty_result_title else R.string.statement_error_title
            ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(state.reason.toStringRes()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))

        if (state.canReturnToPageSelection) {
            ExpressiveButton(
                onClick = onReturnToPageSelection,
                size = ExpressiveButtonSize.MEDIUM,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("statement_error_repick_pages_btn")
            ) {
                Text(stringResource(R.string.statement_action_back_pages))
            }
            if (!state.isEmptyResult) {
                Spacer(modifier = Modifier.height(10.dp))
                ExpressiveButton(
                    onClick = onRetryAnalyze,
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.MEDIUM,
                    hasStartIcon = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_error_retry_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(ExpressiveButtonSize.MEDIUM.iconSize())
                    )
                    Spacer(modifier = Modifier.width(ExpressiveButtonSize.MEDIUM.iconSpacing()))
                    Text(stringResource(R.string.statement_action_retry))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        ExpressiveButton(
            onClick = onPickAnotherPdf,
            variant = if (state.canReturnToPageSelection) {
                ExpressiveButtonVariant.TEXT
            } else {
                ExpressiveButtonVariant.FILLED
            },
            size = ExpressiveButtonSize.MEDIUM,
            hasStartIcon = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("statement_error_pick_pdf_btn")
        ) {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(ExpressiveButtonSize.MEDIUM.iconSize())
            )
            Spacer(modifier = Modifier.width(ExpressiveButtonSize.MEDIUM.iconSpacing()))
            Text(stringResource(R.string.statement_action_pick_another_pdf))
        }
    }
}

/** 將型別化錯誤原因映射為對應的雙語正向友善字串資源。 */
fun StatementImportErrorReason.toStringRes(): Int = when (this) {
    StatementImportErrorReason.CANNOT_READ_FILE -> R.string.statement_err_cannot_read_file
    StatementImportErrorReason.FILE_TOO_LARGE -> R.string.statement_err_file_too_large
    StatementImportErrorReason.CACHE_EXPIRED -> R.string.statement_err_cache_expired
    StatementImportErrorReason.EMPTY_PDF -> R.string.statement_err_empty_pdf
    StatementImportErrorReason.CORRUPTED_PDF -> R.string.statement_err_corrupted_pdf
    StatementImportErrorReason.RENDER_FAILED -> R.string.statement_err_render_failed
    StatementImportErrorReason.AI_FORMAT_INVALID -> R.string.statement_err_ai_format_invalid
    StatementImportErrorReason.AI_TIMEOUT -> R.string.statement_err_ai_timeout
    StatementImportErrorReason.AI_TEMPLATE_NOT_FOUND -> R.string.statement_err_ai_template_not_found
    StatementImportErrorReason.AI_TEMPORARILY_PAUSED -> R.string.statement_err_ai_paused
    StatementImportErrorReason.AI_FAILED -> R.string.statement_err_ai_failed
    StatementImportErrorReason.NO_TRANSACTIONS_FOUND -> R.string.statement_err_no_transactions
    StatementImportErrorReason.UNLOCK_FAILED -> R.string.statement_err_unlock_failed
}

@Preview(name = "Statement Unlock (zh-TW)", locale = "zh-rTW", showBackground = true)
@Composable
private fun StatementImportPasswordPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementPasswordStage(
            state = StatementImportSessionState.PasswordRequired(
                fileName = "202605_statement.pdf",
                isWrongPassword = true
            ),
            onSubmitPassword = {},
            onPickAnotherPdf = {}
        )
    }
}

@Preview(name = "Statement Unlock (en)", locale = "en", showBackground = true)
@Composable
private fun StatementImportPasswordPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementPasswordStage(
            state = StatementImportSessionState.PasswordRequired(
                fileName = "202605_statement.pdf",
                isWrongPassword = false
            ),
            onSubmitPassword = {},
            onPickAnotherPdf = {}
        )
    }
}

@Preview(name = "Statement Pages (zh-TW)", locale = "zh-rTW", showBackground = true)
@Composable
private fun StatementImportPageSelectionPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementPageSelectionStage(
            state = StatementImportSessionState.PageSelection(
                fileName = "202605_statement.pdf",
                pageCount = 3,
                thumbnails = List(3) { idx ->
                    StatementPdfPagePreview(pageIndex = idx, widthPx = 100, heightPx = 140, thumbnail = null)
                },
                selectedPages = setOf(0, 1)
            ),
            onTogglePage = {},
            onToggleSelectAll = {},
            onAnalyze = {}
        )
    }
}

@Preview(name = "Statement Pages (en)", locale = "en", showBackground = true)
@Composable
private fun StatementImportPageSelectionPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementPageSelectionStage(
            state = StatementImportSessionState.PageSelection(
                fileName = "202605_statement.pdf",
                pageCount = 3,
                thumbnails = List(3) { idx ->
                    StatementPdfPagePreview(pageIndex = idx, widthPx = 100, heightPx = 140, thumbnail = null)
                },
                selectedPages = setOf(0, 1)
            ),
            onTogglePage = {},
            onToggleSelectAll = {},
            onAnalyze = {}
        )
    }
}
