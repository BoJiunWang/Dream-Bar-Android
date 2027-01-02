package io.github.bojiunwang.dreambar.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.LocalIsDarkTheme
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import io.github.bojiunwang.dreambar.ui.theme.tabular

/**
 * 檔案層級：UI / 官方 Material Design 3 Expressive 互動元件封裝層
 * 套用模式：Facade Pattern（統一委派給官方 Material 3 Expressive 元件）
 * 原生 API：ButtonDefaults.shapesFor/contentPaddingFor/textStyleFor/iconSizeFor、IconButtonDefaults.shapes()、ToggleButton、
 *           ButtonGroupDefaults.connectedLeading/Middle/TrailingButtonShapes()、
 *           ButtonGroupDefaults.ConnectedSpaceBetween、FloatingActionButton、FloatingActionButtonMenu、
 *           ToggleFloatingActionButton、FloatingActionButtonMenuItem、FilterChip、
 *           DropdownMenuPopup、DropdownMenuGroup、MenuDefaults.DropdownMenuGroupLabel、
 *           SelectableDropdownMenuItem、CompatCapturedAnimatedVisibility
 */
enum class ExpressiveButtonVariant {
    FILLED,
    TONAL,
    OUTLINED,
    DANGER,
    TEXT
}

/**
 * 官方 Material 3 Expressive 按鈕尺寸：XS 32 / S 40 / M 56 / L 96dp（見 [containerHeight]）。
 * 高度取自 `ButtonDefaults.*ContainerHeight`，內距、形狀、字級、圖示尺寸皆由該高度經
 * `ButtonDefaults.contentPaddingFor / shapesFor / textStyleFor / iconSizeFor` 推導，不再自訂 dp。
 */
enum class ExpressiveButtonSize {
    EXTRA_SMALL,
    SMALL,
    MEDIUM,
    LARGE
}

/**
 * 取得官方 token 高度。`ExtraSmall/Medium/LargeContainerHeight` 為實驗 API，故在此集中 OptIn，
 * 其餘呼叫端不必再各自標註。`ButtonDefaults.MinHeight` 即官方預設 Small（40dp）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun ExpressiveButtonSize.containerHeight(): Dp = when (this) {
    ExpressiveButtonSize.EXTRA_SMALL -> ButtonDefaults.ExtraSmallContainerHeight
    ExpressiveButtonSize.SMALL -> ButtonDefaults.MinHeight
    ExpressiveButtonSize.MEDIUM -> ButtonDefaults.MediumContainerHeight
    ExpressiveButtonSize.LARGE -> ButtonDefaults.LargeContainerHeight
}

/** 官方該尺寸的圖示大小（`ButtonDefaults.iconSizeFor`）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun ExpressiveButtonSize.iconSize(): Dp = ButtonDefaults.iconSizeFor(containerHeight())

/** 官方該尺寸的圖示與文字間距（`ButtonDefaults.iconSpacingFor`）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun ExpressiveButtonSize.iconSpacing(): Dp = ButtonDefaults.iconSpacingFor(containerHeight())

/**
 * 官方 Material 3 Expressive 按鈕（啟用官方 ButtonDefaults.shapesFor(height) 按壓形變動效）。
 * 觸控目標：Button 內部的 Surface(onClick) 會自動補足 48dp 最小互動區（XS 32dp 亦然，未實機驗證）。
 *
 * @param hasStartIcon 內容是否以圖示開頭，官方 contentPaddingFor 會據此縮減起始內距
 * @param colors 可選的配對色票（例如在 `tertiaryContainer` 提示條上明確傳入 `onTertiaryContainer` /
 *               `tertiaryContainer` 配對，避免預設 `primary` 字色在 Dynamic Color 下對比度不足）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ExpressiveButtonVariant = ExpressiveButtonVariant.FILLED,
    size: ExpressiveButtonSize = ExpressiveButtonSize.SMALL,
    enabled: Boolean = true,
    contentPadding: PaddingValues? = null,
    hasStartIcon: Boolean = false,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit
) {
    val height = size.containerHeight()
    val effectivePadding = contentPadding
        ?: ButtonDefaults.contentPaddingFor(height, hasStartIcon = hasStartIcon)
    val sizedModifier = modifier.heightIn(min = height)
    val expressiveShapes = ButtonDefaults.shapesFor(height)
    // 官方 textStyleFor：M 以上字級會放大，S 以下維持 labelLarge
    val styledContent: @Composable RowScope.() -> Unit = {
        ProvideTextStyle(ButtonDefaults.textStyleFor(height)) { content() }
    }
    val currentMinTouch = LocalMinimumInteractiveComponentSize.current
    val effectiveMinTouch = if (size == ExpressiveButtonSize.EXTRA_SMALL && currentMinTouch != Dp.Unspecified) {
        minOf(currentMinTouch, 36.dp)
    } else {
        currentMinTouch
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides effectiveMinTouch) {
        when (variant) {
            ExpressiveButtonVariant.FILLED -> Button(
                onClick = onClick,
                enabled = enabled,
                shapes = expressiveShapes,
                colors = colors ?: ButtonDefaults.buttonColors(),
                contentPadding = effectivePadding,
                modifier = sizedModifier,
                content = styledContent
            )

            ExpressiveButtonVariant.TONAL -> FilledTonalButton(
                onClick = onClick,
                enabled = enabled,
                shapes = expressiveShapes,
                colors = colors ?: ButtonDefaults.filledTonalButtonColors(),
                contentPadding = effectivePadding,
                modifier = sizedModifier,
                content = styledContent
            )

            ExpressiveButtonVariant.OUTLINED -> OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shapes = expressiveShapes,
                colors = colors ?: ButtonDefaults.outlinedButtonColors(),
                contentPadding = effectivePadding,
                modifier = sizedModifier,
                content = styledContent
            )

            ExpressiveButtonVariant.DANGER -> Button(
                onClick = onClick,
                enabled = enabled,
                shapes = expressiveShapes,
                colors = colors ?: ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                contentPadding = effectivePadding,
                modifier = sizedModifier,
                content = styledContent
            )

            ExpressiveButtonVariant.TEXT -> TextButton(
                onClick = onClick,
                enabled = enabled,
                shapes = expressiveShapes,
                colors = colors ?: ButtonDefaults.textButtonColors(),
                contentPadding = contentPadding ?: ButtonDefaults.TextButtonContentPadding,
                modifier = sizedModifier,
                content = styledContent
            )
        }
    }
}

enum class ExpressiveIconButtonStyle {
    FILLED,
    TONAL,
    OUTLINED,
    STANDARD,
    DANGER_TONAL
}

/**
 * 官方 Material 3 Expressive 圖示按鈕（啟用官方 IconButtonDefaults.shapes() 按壓形變動效）。
 *
 * `OUTLINED` 變體顯式指定 `outlineVariant` 依深淺色調整透明度，搭配 `surfaceContainerLow` 柔和底色；
 * 避免 M3 預設以 `LocalContentColor`（淺色動態配色下接近純黑）繪製外框而顯得視覺過重。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    style: ExpressiveIconButtonStyle = ExpressiveIconButtonStyle.TONAL,
    enabled: Boolean = true,
    iconSize: Dp = 20.dp
) {
    val expressiveShapes = IconButtonDefaults.shapes()
    val iconContent: @Composable () -> Unit = {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize)
        )
    }

    when (style) {
        ExpressiveIconButtonStyle.FILLED -> FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            modifier = modifier,
            content = iconContent
        )

        ExpressiveIconButtonStyle.TONAL -> FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            modifier = modifier,
            content = iconContent
        )

        ExpressiveIconButtonStyle.OUTLINED -> {
            val borderAlpha = when {
                !enabled -> 0.30f
                LocalIsDarkTheme.current -> 0.72f
                else -> 0.60f
            }
            OutlinedIconButton(
                onClick = onClick,
                enabled = enabled,
                shapes = expressiveShapes,
                colors = IconButtonDefaults.outlinedIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = borderAlpha)
                ),
                modifier = modifier,
                content = iconContent
            )
        }

        ExpressiveIconButtonStyle.STANDARD -> IconButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            modifier = modifier,
            content = iconContent
        )

        ExpressiveIconButtonStyle.DANGER_TONAL -> FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ),
            modifier = modifier,
            content = iconContent
        )
    }
}

/**
 * 官方 Material 3 FloatingActionButton。
 * 出現／消失使用官方 `Modifier.animateFloatingActionButton`（縮放 + 淡入淡出，spec 取自 MotionScheme）。
 * 單顆 FAB 在官方 API 沒有按壓形變參數（形變只存在於 `ToggleFloatingActionButton`／FAB Menu），
 * 因此外觀沿用 `FloatingActionButtonDefaults.shape`，不另外模擬形變。
 * 隱藏時元件仍在組合中（才能播收合動畫），所以另外標成對無障礙服務不可見，避免 TalkBack 讀到看不見的按鈕。
 *
 * @param visible false 時縮小並淡出
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveFab(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    visible: Boolean = true
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier
            .animateFloatingActionButton(visible = visible, alignment = Alignment.BottomEnd)
            .semantics { if (!visible) hideFromAccessibility() }
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}

/**
 * 展開式快速新增選單（M3 Expressive FAB Menu）單一膠囊動作項目。
 *
 * 為什麼這樣設計（Why）：
 * 以 `@Immutable` 封裝圖示、文案、測試標籤與回呼，讓 [ExpressiveFabMenu] 以純資料驅動渲染，
 * Compose 編譯器在展開彈簧動畫期間可略過未變動項目的多餘重組。
 */
@Immutable
data class ExpressiveFabMenuAction(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * 官方 Material 3 Expressive 原地展開式膠囊選單（`FloatingActionButtonMenu` + `ToggleFloatingActionButton`）。
 *
 * 為什麼這樣設計（Why）：
 * - 將 `FloatingActionButtonMenu`、`ToggleFloatingActionButton`、`FloatingActionButtonMenuItem`、
 *   系統返回鍵收合（`BackHandler`）、無障礙遍歷順序與觸覺回饋集中封裝在共用元件層，避免各畫面各自手刻展開動畫。
 * - 收合態按鈕沿用 `primaryContainer`／`onPrimaryContainer`，與其他單鍵頁籤的 [ExpressiveFab]
 *   視覺語彙完全一致；展開態自動平滑變形為 `primary` 圓形「×」關閉按鈕。
 * - [actions] 由上至下展開於主按鈕上方，因此清單最後一項會排在最下方、最靠近單手大拇指。
 *
 * @param expanded 目前是否為展開狀態（State Hoisting，供外層與點擊背景遮罩、切換頁籤自動收合連動）
 * @param onExpandedChange 使用者點擊切換鈕、按系統返回鍵或選取任一項目時的展開狀態回呼
 * @param actions 由上而下呈現於主按鈕上方的膠囊動作清單
 * @param openContentDescription 收合時主按鈕的無障礙朗讀文字
 * @param closeContentDescription 展開時關閉按鈕的無障礙朗讀文字
 * @param visible false 時由官方 `Modifier.animateFloatingActionButton` 縮小淡出並對無障礙隱藏
 * @param toggleTestTag 主按鈕的自動化測試標記
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveFabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    actions: List<ExpressiveFabMenuAction>,
    openContentDescription: String,
    closeContentDescription: String,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    toggleTestTag: String = "fab_menu_toggle"
) {
    val haptic = LocalHapticFeedback.current
    val effectiveExpanded = expanded && visible
    val containerColorScheme = ToggleFloatingActionButtonDefaults.containerColor(
        initialColor = MaterialTheme.colorScheme.primaryContainer,
        finalColor = MaterialTheme.colorScheme.primary
    )
    val iconColorScheme = ToggleFloatingActionButtonDefaults.iconColor(
        initialColor = MaterialTheme.colorScheme.onPrimaryContainer,
        finalColor = MaterialTheme.colorScheme.onPrimary
    )

    // 展開狀態下攔截系統返回鍵，優先收合選單而不離開主畫面
    BackHandler(enabled = effectiveExpanded) {
        onExpandedChange(false)
    }

    FloatingActionButtonMenu(
        expanded = effectiveExpanded,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = effectiveExpanded,
                onCheckedChange = { next ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpandedChange(next)
                },
                containerColor = containerColorScheme,
                modifier = Modifier
                    .animateFloatingActionButton(
                        visible = visible,
                        alignment = Alignment.BottomEnd
                    )
                    .semantics {
                        // 比照官方 M3 範例將展開切換鈕置於遍歷順序最前，方便螢幕閱讀器優先收合
                        traversalIndex = -1f
                        contentDescription = if (effectiveExpanded) {
                            closeContentDescription
                        } else {
                            openContentDescription
                        }
                        if (!visible) hideFromAccessibility()
                    }
                    .testTag(toggleTestTag)
            ) {
                val imageVector by remember {
                    derivedStateOf {
                        if (checkedProgress > 0.5f) Icons.Default.Close else Icons.Default.Add
                    }
                }
                Icon(
                    painter = rememberVectorPainter(imageVector),
                    contentDescription = null,
                    modifier = Modifier.animateIcon(
                        checkedProgress = { checkedProgress },
                        color = iconColorScheme
                    )
                )
            }
        }
    ) {
        actions.forEachIndexed { index, action ->
            FloatingActionButtonMenuItem(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpandedChange(false)
                    action.onClick()
                },
                icon = {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null
                    )
                },
                text = {
                    Text(
                        text = action.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier
                    .semantics {
                        isTraversalGroup = true
                        // 最後一項提供自訂無障礙關閉動作，讓鍵盤／TalkBack 使用者可直接收合選單
                        if (index == actions.lastIndex) {
                            customActions = listOf(
                                CustomAccessibilityAction(
                                    label = closeContentDescription,
                                    action = {
                                        onExpandedChange(false)
                                        true
                                    }
                                )
                            )
                        }
                    }
                    .testTag(action.testTag)
            )
        }
    }
}

/**
 * 官方 Material 3 FilterChip（收斂最小觸控高度至 36dp，避免多行換列時垂直間距過度留白）。
 * 未選取外框依深淺色調整 `outlineVariant` 透明度，讓動態配色下的多顆篩選膠囊保持輕盈易讀。
 *
 * @param showCheckmark 未指定 [leadingIcon] 且選中時是否顯示預設勾選圖示
 * @param leadingIcon 選配的前置圖示，指定時會取代預設勾選圖示（適合彩色分類晶片列等場景）
 * @param leadingIconTint 未選取狀態下 [leadingIcon] 的著色；為 `null` 時退回預設 `onSurfaceVariant`
 * @param selectedContainerColor 選取狀態背景色（預設為主題 `primary`；自訂分類色時請搭配高對比 [selectedContentColor]）
 * @param selectedContentColor 選取狀態文字與前置圖示著色（預設為主題 `onPrimary`）
 */
@Composable
fun ExpressiveSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showCheckmark: Boolean = true,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    selectedBorderColor: Color = selectedContainerColor
) {
    val currentMinTouch = LocalMinimumInteractiveComponentSize.current
    val compactMinTouch = if (currentMinTouch == Dp.Unspecified) {
        Dp.Unspecified
    } else {
        minOf(currentMinTouch, 36.dp)
    }
    val unselectedBorderAlpha = if (LocalIsDarkTheme.current) 0.72f else 0.58f
    val resolvedLeadingIcon: (@Composable () -> Unit)? = when {
        leadingIcon != null -> {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
            }
        }
        selected && showCheckmark -> {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
            }
        }
        else -> null
    }
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides compactMinTouch) {
        FilterChip(
            selected = selected,
            enabled = enabled,
            onClick = onClick,
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = resolvedLeadingIcon,
            colors = FilterChipDefaults.filterChipColors(
                containerColor = containerColor,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                iconColor = leadingIconTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                selectedContainerColor = selectedContainerColor,
                selectedLabelColor = selectedContentColor,
                selectedLeadingIconColor = selectedContentColor
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = enabled,
                selected = selected,
                borderColor = MaterialTheme.colorScheme.outline.copy(alpha = unselectedBorderAlpha),
                selectedBorderColor = selectedBorderColor
            ),
            modifier = modifier
        )
    }
}

/**
 * 橫向捲動的官方 Material 3 FilterChip 列。
 */
@Composable
fun <T> ExpressiveSelectChipRow(
    items: List<T>,
    isSelected: (T) -> Boolean,
    labelProvider: @Composable (T) -> String,
    onItemClick: (T) -> Unit,
    modifier: Modifier = Modifier,
    showCheckmark: Boolean = true,
    tagProvider: ((T) -> String)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            ExpressiveSelectChip(
                label = labelProvider(item),
                selected = isSelected(item),
                onClick = { onItemClick(item) },
                showCheckmark = showCheckmark,
                modifier = tagProvider?.invoke(item)?.let { Modifier.testTag(it) } ?: Modifier
            )
        }
    }
}

/**
 * 官方 Material 3 Expressive Connected Button Group：
 * 使用官方 `ToggleButton` 搭配 `ButtonGroupDefaults.ConnectedSpaceBetween` 與
 * `connectedLeadingButtonShapes()` / `connectedMiddleButtonShapes()` / `connectedTrailingButtonShapes()`，
 * 選中項自動以官方彈簧物理形變為完整膠囊。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveConnectedButtonGroup(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    labelProvider: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    iconProvider: ((T) -> ImageVector)? = null,
    tagProvider: ((T) -> String)? = null,
    equalWeights: Boolean = true,
    showCheckmarkWhenSelected: Boolean = false,
    onElevatedSurface: Boolean = false,
    size: ExpressiveButtonSize = ExpressiveButtonSize.SMALL
) {
    if (items.isEmpty()) return

    // 官方 token：ToggleButtonDefaults.shapesFor / iconSizeFor / textStyleFor
    // 等寬模式（equalWeights = true）優先完整呈現文案：放寬水平內距、最多兩行置中，並以 IntrinsicSize.Max 齊平各按鈕高度
    val height = size.containerHeight()
    val contentPadding = if (equalWeights) {
        when (size) {
            ExpressiveButtonSize.EXTRA_SMALL -> PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ExpressiveButtonSize.SMALL -> PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            else -> PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        }
    } else {
        ButtonDefaults.contentPaddingFor(height)
    }

    val rowModifier = if (equalWeights) {
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    } else {
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = item == selectedItem
            val itemIcon = iconProvider?.invoke(item)
            val baseModifier = Modifier
                .heightIn(min = height)
                .semantics { role = Role.RadioButton }
                .let { mod -> if (equalWeights) mod.weight(1f).fillMaxHeight() else mod }
                .let { mod -> tagProvider?.invoke(item)?.let { mod.testTag(it) } ?: mod }

            val buttonContent: @Composable RowScope.() -> Unit = {
                val leadingVector = when {
                    isSelected && showCheckmarkWhenSelected -> Icons.Default.Check
                    itemIcon != null -> itemIcon
                    else -> null
                }
                if (leadingVector != null) {
                    Icon(
                        imageVector = leadingVector,
                        contentDescription = null,
                        modifier = Modifier.size(size.iconSize())
                    )
                    Spacer(modifier = Modifier.width(size.iconSpacing()))
                }
                Text(
                    text = labelProvider(item),
                    style = ButtonDefaults.textStyleFor(height),
                    textAlign = TextAlign.Center,
                    maxLines = if (equalWeights) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = equalWeights
                )
            }

            // 統一以目前主題色階建構 ToggleButtonColors，在表面與提升容器上維持一致對比
            val colorScheme = MaterialTheme.colorScheme
            val buttonColors = ToggleButtonColors(
                containerColor = if (onElevatedSurface) {
                    colorScheme.surfaceContainerHighest
                } else {
                    colorScheme.surfaceContainer
                },
                contentColor = colorScheme.onSurfaceVariant,
                disabledContainerColor = colorScheme.onSurface.copy(alpha = 0.12f),
                disabledContentColor = colorScheme.onSurface.copy(alpha = 0.38f),
                checkedContainerColor = colorScheme.primary,
                checkedContentColor = colorScheme.onPrimary
            )

            if (items.size == 1) {
                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { onItemSelected(item) },
                    shapes = ToggleButtonDefaults.shapesFor(height),
                    colors = buttonColors,
                    contentPadding = contentPadding,
                    modifier = baseModifier,
                    content = buttonContent
                )
            } else {
                val buttonShapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { onItemSelected(item) },
                    shapes = buttonShapes,
                    colors = buttonColors,
                    contentPadding = contentPadding,
                    modifier = baseModifier,
                    content = buttonContent
                )
            }
        }
    }
}

/**
 * 官方 Material 3 Expressive 多選 Connected Button Group：
 * 以官方 `ToggleButton` 搭配 `ButtonGroupDefaults.ConnectedSpaceBetween` 與
 * `connectedLeading/Middle/TrailingButtonShapes()` 實作多選切換群組；
 * 預設於選中時顯示勾選圖示（[showCheckmarkWhenSelected] = true）並宣告 `Role.Checkbox`，
 * 兼顧無障礙朗讀與色弱友善（不單靠色彩傳達選中狀態）。
 * 當 [equalWeights] 為 true 時允許最多兩行置中顯示並以 `IntrinsicSize.Max` 齊平按鈕高度，避免選項文字被截斷。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveMultiSelectButtonGroup(
    items: List<T>,
    selectedItems: Set<T>,
    onItemToggle: (T) -> Unit,
    labelProvider: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    tagProvider: ((T) -> String)? = null,
    equalWeights: Boolean = true,
    showCheckmarkWhenSelected: Boolean = true,
    onElevatedSurface: Boolean = false,
    size: ExpressiveButtonSize = ExpressiveButtonSize.SMALL
) {
    if (items.isEmpty()) return

    val height = size.containerHeight()
    val contentPadding = if (equalWeights) {
        when (size) {
            ExpressiveButtonSize.EXTRA_SMALL -> PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ExpressiveButtonSize.SMALL -> PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            else -> PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        }
    } else {
        ButtonDefaults.contentPaddingFor(height)
    }
    val rowModifier = if (equalWeights) {
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    } else {
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val colorScheme = MaterialTheme.colorScheme
        val buttonColors = ToggleButtonColors(
            containerColor = if (onElevatedSurface) {
                colorScheme.surfaceContainerHighest
            } else {
                colorScheme.surfaceContainer
            },
            contentColor = colorScheme.onSurfaceVariant,
            disabledContainerColor = colorScheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = colorScheme.onSurface.copy(alpha = 0.38f),
            checkedContainerColor = colorScheme.primary,
            checkedContentColor = colorScheme.onPrimary
        )

        items.forEachIndexed { index, item ->
            val isSelected = item in selectedItems
            val baseModifier = Modifier
                .heightIn(min = height)
                .semantics { role = Role.Checkbox }
                .let { mod -> if (equalWeights) mod.weight(1f).fillMaxHeight() else mod }
                .let { mod -> tagProvider?.invoke(item)?.let { mod.testTag(it) } ?: mod }

            val buttonShapes = if (items.size == 1) {
                ToggleButtonDefaults.shapesFor(height)
            } else {
                when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
            }

            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onItemToggle(item) },
                shapes = buttonShapes,
                colors = buttonColors,
                contentPadding = contentPadding,
                modifier = baseModifier
            ) {
                if (isSelected && showCheckmarkWhenSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(size.iconSize())
                    )
                    Spacer(modifier = Modifier.width(size.iconSpacing()))
                }
                Text(
                    text = labelProvider(item),
                    style = ButtonDefaults.textStyleFor(height),
                    textAlign = TextAlign.Center,
                    maxLines = if (equalWeights) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = equalWeights
                )
            }
        }
    }
}

/**
 * 原地刪除確認元件，使用官方 Material 3 Expressive 按壓形變按鈕與 MotionScheme 過場。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveInlineDeleteAction(
    isConfirming: Boolean,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier,
    deleteButtonTag: String? = null,
    confirmButtonTag: String? = null,
    leadingActions: (@Composable RowScope.() -> Unit)? = null
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = isConfirming,
        transitionSpec = {
            fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
        },
        label = "inline_delete_confirm",
        modifier = modifier
    ) { confirming ->
        if (confirming) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancelDelete,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                Button(
                    onClick = onConfirmDelete,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = confirmButtonTag?.let { Modifier.testTag(it) } ?: Modifier
                ) {
                    Text(stringResource(R.string.ledger_delete_confirm))
                }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                leadingActions?.invoke(this)
                FilledTonalIconButton(
                    onClick = onRequestDelete,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = deleteButtonTag?.let { Modifier.testTag(it) } ?: Modifier
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.ledger_delete),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * 數字／金額平滑滾動過渡元件（`ExpressiveAnimatedAmount`）：
 * 統一使用 M3 Expressive `motionScheme.fastSpatialSpec()` 與 `fastEffectsSpec()` 執行輕巧垂直滑動淡入，
 * 自動啟用等寬數字（`tabular()`），並在系統啟用減少動態（`MaterialTheme.reducedMotion`）時直接靜態更新。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveAnimatedAmount(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    autoSize: TextAutoSize? = null
) {
    if (MaterialTheme.reducedMotion) {
        Text(
            text = text,
            style = style.tabular(),
            color = color,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = overflow,
            autoSize = autoSize,
            modifier = modifier
        )
        return
    }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(animationSpec = motion.fastSpatialSpec()) { h -> h / 3 } +
                fadeIn(animationSpec = motion.fastEffectsSpec())) togetherWith
                (slideOutVertically(animationSpec = motion.fastSpatialSpec()) { h -> -h / 3 } +
                    fadeOut(animationSpec = motion.fastEffectsSpec()))
        },
        label = "expressive_animated_amount",
        modifier = modifier
    ) { displayText ->
        Text(
            text = displayText,
            style = style.tabular(),
            color = color,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = overflow,
            autoSize = autoSize
        )
    }
}

/**
 * 共用 M3 Expressive 排序圖示按鈕（含官方單選彈出選單與三態回饋）：
 *
 * 為什麼設計為固定 40dp（48dp 觸控目標）的圖示按鈕而非長文字按鈕：
 * 1. 與左側狀態篩選群組併成單列時，不擠壓 4 段篩選文字寬度，也能永遠固定在右側不被捲出畫面。
 * 2. 透過三態外觀（預設收合 `OUTLINED`、非預設收合 `TONAL`＋右上雙色圓點、展開 `FILLED`）提供色弱友善的狀態回饋。
 * 3. 選單採用官方 M3 `1.6.0-alpha03` `DropdownMenuPopup`、`DropdownMenuGroup`、`MenuDefaults.DropdownMenuGroupLabel`
 *    與 `SelectableDropdownMenuItem`，原生支援物理形狀變形與 TalkBack `selected` 無障礙語意。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveSortIconButton(
    options: List<T>,
    selectedOption: T,
    onOptionSelected: (T) -> Unit,
    optionLabelProvider: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    menuTitle: String = stringResource(R.string.charity_sort_menu_title),
    isActiveSort: Boolean = false,
    buttonTestTag: String? = null,
    optionTagProvider: ((T) -> String)? = null
) {
    if (options.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = optionLabelProvider(selectedOption)
    val accessibleDescription = "$menuTitle: $selectedLabel"

    Box(modifier = modifier) {
        ExpressiveIconButton(
            onClick = { expanded = !expanded },
            icon = Icons.AutoMirrored.Filled.Sort,
            contentDescription = accessibleDescription,
            style = when {
                expanded -> ExpressiveIconButtonStyle.FILLED
                isActiveSort -> ExpressiveIconButtonStyle.TONAL
                else -> ExpressiveIconButtonStyle.OUTLINED
            },
            modifier = buttonTestTag?.let { Modifier.testTag(it) } ?: Modifier
        )

        // 非預設排序且收合時以形狀＋明度雙重圓點標記（色弱友善，不單靠色彩傳達狀態）
        if (isActiveSort && !expanded) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        DropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                MenuDefaults.DropdownMenuGroupLabel {
                    Text(text = menuTitle)
                }
                options.forEachIndexed { index, option ->
                    val isSelected = option == selectedOption
                    SelectableDropdownMenuItem(
                        selected = isSelected,
                        onClick = {
                            onOptionSelected(option)
                            expanded = false
                        },
                        text = {
                            Text(
                                text = optionLabelProvider(option),
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        shapes = MenuDefaults.itemShape(index, options.size),
                        selectedLeadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                            )
                        },
                        modifier = optionTagProvider?.invoke(option)?.let { Modifier.testTag(it) } ?: Modifier
                    )
                }
            }
        }
    }
}

/**
 * 共用 M3 Expressive 單列「狀態篩選＋排序」操作列（`ExpressiveFilterSortBar`）：
 *
 * 為什麼將篩選與排序合併成同一列：
 * 1. 相較於「獨立排序列＋篩選列」，預設排序下直接省下約 52dp 垂直空間，讓首屏露出更多清單卡片。
 * 2. 左側 `ExpressiveConnectedButtonGroup(equalWeights = false)` 搭配 `weight(1f)` 支援窄螢幕橫向滑動，
 *    右側 `ExpressiveSortIconButton` 固定可見不隨滑動消失；無資料時右側按鈕平滑水平收合。
 * 3. 僅於套用非預設排序時才展開下方精簡提示文字，兼具清爽版面與清楚的排序狀態辨識。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <F, S> ExpressiveFilterSortBar(
    filterItems: List<F>,
    selectedFilter: F,
    onFilterSelected: (F) -> Unit,
    filterLabelProvider: @Composable (F) -> String,
    sortOptions: List<S>,
    selectedSortOption: S,
    onSortOptionSelected: (S) -> Unit,
    sortOptionLabelProvider: @Composable (S) -> String,
    modifier: Modifier = Modifier,
    showSortButton: Boolean = true,
    isActiveSort: Boolean = false,
    sortMenuTitle: String = stringResource(R.string.charity_sort_menu_title),
    filterTagProvider: ((F) -> String)? = null,
    sortButtonTestTag: String? = null,
    sortOptionTagProvider: ((S) -> String)? = null,
    activeSortLabelTestTag: String? = null
) {
    val motion = MaterialTheme.motionScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveConnectedButtonGroup(
                items = filterItems,
                selectedItem = selectedFilter,
                onItemSelected = onFilterSelected,
                labelProvider = filterLabelProvider,
                tagProvider = filterTagProvider,
                equalWeights = false,
                modifier = Modifier.weight(1f)
            )

            CompatCapturedAnimatedVisibility(
                visible = showSortButton && sortOptions.isNotEmpty(),
                enter = fadeIn(motion.fastEffectsSpec()) +
                    expandHorizontally(motion.defaultSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) +
                    shrinkHorizontally(motion.defaultSpatialSpec())
            ) {
                ExpressiveSortIconButton(
                    options = sortOptions,
                    selectedOption = selectedSortOption,
                    onOptionSelected = onSortOptionSelected,
                    optionLabelProvider = sortOptionLabelProvider,
                    menuTitle = sortMenuTitle,
                    isActiveSort = isActiveSort,
                    buttonTestTag = sortButtonTestTag,
                    optionTagProvider = sortOptionTagProvider
                )
            }
        }

        CompatCapturedAnimatedVisibility(
            visible = showSortButton && isActiveSort && sortOptions.isNotEmpty(),
            enter = fadeIn(motion.fastEffectsSpec()) +
                expandVertically(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) +
                shrinkVertically(motion.defaultSpatialSpec())
        ) {
            Text(
                text = stringResource(
                    R.string.charity_sort_current_label,
                    sortOptionLabelProvider(selectedSortOption)
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .let { base -> activeSortLabelTestTag?.let { base.testTag(it) } ?: base }
            )
        }
    }
}

@Composable
private fun ExpressiveFilterSortBarPreviewContent() {
    val filters = listOf(
        R.string.charity_filter_all,
        R.string.charity_filter_active,
        R.string.charity_filter_paused,
        R.string.charity_filter_one_time
    )
    val sortOptions = listOf(
        R.string.charity_sort_default,
        R.string.charity_sort_cumulative_desc,
        R.string.charity_sort_amount_desc
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ExpressiveFilterSortBar(
            filterItems = filters,
            selectedFilter = filters.first(),
            onFilterSelected = {},
            filterLabelProvider = { stringResource(it) },
            sortOptions = sortOptions,
            selectedSortOption = sortOptions.first(),
            onSortOptionSelected = {},
            sortOptionLabelProvider = { stringResource(it) },
            isActiveSort = false
        )
        ExpressiveFilterSortBar(
            filterItems = filters,
            selectedFilter = filters.first(),
            onFilterSelected = {},
            filterLabelProvider = { stringResource(it) },
            sortOptions = sortOptions,
            selectedSortOption = sortOptions[1],
            onSortOptionSelected = {},
            sortOptionLabelProvider = { stringResource(it) },
            isActiveSort = true
        )
        ExpressiveSelectChipRow(
            items = listOf(
                "所有銀行",
                "中國信託",
                "台新銀行",
                "玉山銀行",
                "台北富邦"
            ),
            isSelected = { it == "所有銀行" },
            labelProvider = { it },
            onItemClick = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, locale = "zh-rTW")
@Composable
private fun ExpressiveFilterSortBarPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.ZH_TW) {
        ExpressiveFilterSortBarPreviewContent()
    }
}

@Preview(showBackground = true, widthDp = 412, locale = "zh-rTW")
@Composable
private fun ExpressiveFilterSortBarPreviewDarkZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false, language = AppLanguage.ZH_TW) {
        ExpressiveFilterSortBarPreviewContent()
    }
}

@Preview(showBackground = true, widthDp = 412, locale = "en")
@Composable
private fun ExpressiveFilterSortBarPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.EN) {
        ExpressiveFilterSortBarPreviewContent()
    }
}

@Composable
private fun ExpressiveFabMenuPreviewContent() {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            ExpressiveFabMenu(
                expanded = true,
                onExpandedChange = {},
                actions = listOf(
                    ExpressiveFabMenuAction(
                        label = stringResource(R.string.dashboard_fab_add_daily_expense),
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        testTag = "fab_menu_daily_expense",
                        onClick = {}
                    ),
                    ExpressiveFabMenuAction(
                        label = stringResource(R.string.dashboard_fab_add_installment),
                        icon = Icons.Default.CreditCard,
                        testTag = "fab_menu_installment",
                        onClick = {}
                    )
                ),
                openContentDescription = stringResource(R.string.dashboard_fab_menu_open_cd),
                closeContentDescription = stringResource(R.string.dashboard_fab_menu_close_cd)
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, locale = "zh-rTW")
@Composable
private fun ExpressiveFabMenuPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.ZH_TW) {
        ExpressiveFabMenuPreviewContent()
    }
}

@Preview(showBackground = true, widthDp = 360, locale = "zh-rTW")
@Composable
private fun ExpressiveFabMenuPreviewDarkZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false, language = AppLanguage.ZH_TW) {
        ExpressiveFabMenuPreviewContent()
    }
}

@Preview(showBackground = true, widthDp = 360, locale = "en")
@Composable
private fun ExpressiveFabMenuPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.EN) {
        ExpressiveFabMenuPreviewContent()
    }
}
