package io.github.bojiunwang.dreamprogress.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.ui.theme.motionScheme

/**
 * 檔案層級：UI / Material Design 3 Expressive 互動動作元件庫（ExpressiveComponents）
 * 套用模式：Composite Pattern + Shared Design System Kit
 * 原生 API：MutableInteractionSource、Spring Physics、Accessibility Role Semantics、HapticFeedback
 *
 * 為什麼這樣設計（Why）：
 * 全專案所有按鈕、圖示按鈕、浮動動作鈕、快選膠囊、連結按鈕群組、分離式按鈕與原地刪除確認
 * 皆集中由此檔輸出，確保：
 * 1. 全 App 統一具備 M3 Expressive Shape Morphing 與物理彈簧回饋（fastSpatial / defaultSpatial）。
 * 2. 明亮與深色模式下，任何快選膠囊與按鈕群組皆擁有高對比邊框與清晰選中態，不再出現各頁面樣式分歧。
 * 3. 無障礙觸控面積（≥ 48dp）與觸覺回饋於底層一次收斂，避免重複樣板碼。
 */
enum class ExpressiveButtonVariant {
    FILLED,
    TONAL,
    OUTLINED,
    DANGER,
    TEXT
}

enum class ExpressiveButtonSize(
    val minHeight: Dp,
    val horizontalPadding: Dp,
    val iconSize: Dp
) {
    SMALL(40.dp, 14.dp, 16.dp),
    MEDIUM(48.dp, 20.dp, 18.dp),
    LARGE(56.dp, 24.dp, 20.dp)
}

/**
 * M3 Expressive Shape-Morphing 按鈕：
 * 靜止時為等比例膠囊圓角（50%），按壓瞬間以 fastSpatial 彈簧形變為圓潤方角（26%）並微幅縮放。
 */
@Composable
fun ExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ExpressiveButtonVariant = ExpressiveButtonVariant.FILLED,
    size: ExpressiveButtonSize = ExpressiveButtonSize.MEDIUM,
    enabled: Boolean = true,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerPercent by animateIntAsState(
        targetValue = if (isPressed && enabled) 26 else 50,
        animationSpec = motion.fastSpatialSpec(),
        label = "expressive_btn_radius_pct"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "expressive_btn_scale"
    )

    val colors = when (variant) {
        ExpressiveButtonVariant.FILLED -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
        ExpressiveButtonVariant.TONAL -> ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
        ExpressiveButtonVariant.OUTLINED -> ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary
        )
        ExpressiveButtonVariant.DANGER -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
        ExpressiveButtonVariant.TEXT -> ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.primary
        )
    }

    val border = if (variant == ExpressiveButtonVariant.OUTLINED) {
        BorderStroke(
            width = 1.25.dp,
            color = if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
        )
    } else null

    val effectivePadding = contentPadding ?: PaddingValues(
        horizontal = size.horizontalPadding,
        vertical = 8.dp
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = cornerPercent),
        colors = colors,
        border = border,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp
        ),
        contentPadding = effectivePadding,
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = size.minHeight)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        content = content
    )
}

enum class ExpressiveIconButtonStyle {
    FILLED,
    TONAL,
    OUTLINED,
    STANDARD,
    DANGER_TONAL
}

/**
 * M3 Expressive 形變圖示按鈕：
 * 靜止為正圓形，按壓時以物理彈簧 morph 為 11.dp 圓角方塊，確保 ≥ 48dp 無障礙觸控面積。
 */
@Composable
fun ExpressiveIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    style: ExpressiveIconButtonStyle = ExpressiveIconButtonStyle.TONAL,
    enabled: Boolean = true,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp
) {
    val motion = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed && enabled) 11.dp else visualSize / 2,
        animationSpec = motion.fastSpatialSpec(),
        label = "expressive_icon_btn_radius"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.92f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "expressive_icon_btn_scale"
    )

    val containerColor = when (style) {
        ExpressiveIconButtonStyle.FILLED -> MaterialTheme.colorScheme.primary
        ExpressiveIconButtonStyle.TONAL -> MaterialTheme.colorScheme.secondaryContainer
        ExpressiveIconButtonStyle.OUTLINED -> MaterialTheme.colorScheme.surfaceContainerLowest
        ExpressiveIconButtonStyle.STANDARD -> Color.Transparent
        ExpressiveIconButtonStyle.DANGER_TONAL -> MaterialTheme.colorScheme.errorContainer
    }.let { if (enabled) it else it.copy(alpha = 0.38f) }

    val contentColor = when (style) {
        ExpressiveIconButtonStyle.FILLED -> MaterialTheme.colorScheme.onPrimary
        ExpressiveIconButtonStyle.TONAL -> MaterialTheme.colorScheme.onSecondaryContainer
        ExpressiveIconButtonStyle.OUTLINED -> MaterialTheme.colorScheme.onSurface
        ExpressiveIconButtonStyle.STANDARD -> MaterialTheme.colorScheme.onSurfaceVariant
        ExpressiveIconButtonStyle.DANGER_TONAL -> MaterialTheme.colorScheme.error
    }.let { if (enabled) it else it.copy(alpha = 0.38f) }

    val border = if (style == ExpressiveIconButtonStyle.OUTLINED) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    } else null

    Box(
        modifier = modifier.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = contentColor,
            border = border,
            interactionSource = interactionSource,
            modifier = Modifier
                .size(visualSize)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

/**
 * M3 Expressive Shape-Morphing 浮動動作鈕（FAB）：
 * 靜止為 20.dp 圓潤方角（Squircle），按壓瞬間以 fastSpatial 彈簧變形為 28.dp 圓角並微縮放。
 */
@Composable
fun ExpressiveFab(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val motion = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val radius by animateDpAsState(
        targetValue = if (isPressed) 28.dp else 20.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "expressive_fab_radius"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "expressive_fab_scale"
    )

    FloatingActionButton(
        onClick = onClick,
        shape = RoundedCornerShape(radius),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 4.dp,
            pressedElevation = 2.dp
        ),
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}

/**
 * M3 Expressive 統一快選選項膠囊（Select Chip）：
 * 專為銀行快選與標籤選擇設計，確保在明亮與深色模式下皆極易辨識：
 * - 未選取：高對比 `surfaceContainerLowest` 底色 + 清晰 `1.25.dp` `outline` 邊框 + `primary` 文字
 *   （對齊「銀行資訊與結帳日」的高辨識度外框樣式，絕不融入高層級彈窗背景）。
 * - 已選取：飽和 `primary` 填色 + `onPrimary` 粗體文字 + 勾選圖示 + 彈簧圓角形變。
 */
@Composable
fun ExpressiveSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCheckmark: Boolean = true
) {
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerPercent by animateIntAsState(
        targetValue = if (isPressed) 28 else 50,
        animationSpec = motion.fastSpatialSpec(),
        label = "select_chip_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "select_chip_scale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "select_chip_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "select_chip_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "select_chip_border"
    )

    Surface(
        onClick = {
            if (!selected) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        },
        shape = RoundedCornerShape(percent = cornerPercent),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.25.dp, borderColor),
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (selected && showCheckmark) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * M3 Expressive 橫向捲動快選列：
 * 統一封裝所有銀行快選列表，確保新增分期與銀行資訊設定的選項外觀與觸感完全一致。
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
 * M3 Expressive 連結按鈕群組（Connected Button Group）：
 * - 相鄰按鈕以 3.dp 間隙緊密連結，首尾為大圓角（22.dp），中間交界為小圓角（6.dp）。
 * - 選中項目以 fastSpatial 彈簧變形為完整膠囊並呈現高對比底色。
 * - 當放置於高層級彈窗（`onElevatedSurface = true`）時，未選項目自動改採 `surfaceContainerLowest`
 *   搭配柔和邊框，確保在明亮模式下同樣具備明確輪廓，絕不與彈窗背景融為一體。
 */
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
    onElevatedSurface: Boolean = false
) {
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current

    val rowModifier = if (equalWeights) {
        modifier.fillMaxWidth()
    } else {
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = item == selectedItem
            val isFirst = index == 0
            val isLast = index == items.lastIndex

            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()

            val outerRadius = 22.dp
            val innerRestRadius = 6.dp
            val pressedInnerRadius = 10.dp

            val startCorner by animateDpAsState(
                targetValue = when {
                    isSelected -> outerRadius
                    isFirst -> outerRadius
                    isPressed -> pressedInnerRadius
                    else -> innerRestRadius
                },
                animationSpec = motion.fastSpatialSpec(),
                label = "cbg_start_$index"
            )
            val endCorner by animateDpAsState(
                targetValue = when {
                    isSelected -> outerRadius
                    isLast -> outerRadius
                    isPressed -> pressedInnerRadius
                    else -> innerRestRadius
                },
                animationSpec = motion.fastSpatialSpec(),
                label = "cbg_end_$index"
            )
            val containerColor by animateColorAsState(
                targetValue = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    onElevatedSurface -> MaterialTheme.colorScheme.surfaceContainerLowest
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                animationSpec = motion.fastEffectsSpec(),
                label = "cbg_bg_$index"
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = motion.fastEffectsSpec(),
                label = "cbg_fg_$index"
            )
            val border = if (!isSelected && onElevatedSurface) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            } else null

            val shape = RoundedCornerShape(
                topStart = startCorner,
                bottomStart = startCorner,
                topEnd = endCorner,
                bottomEnd = endCorner
            )

            val itemMod = Modifier
                .then(if (equalWeights) Modifier.weight(1f) else Modifier)
                .defaultMinSize(minHeight = 42.dp)
                .semantics {
                    role = Role.RadioButton
                    selected = isSelected
                }
                .then(
                    tagProvider?.invoke(item)?.let { Modifier.testTag(it) } ?: Modifier
                )

            Surface(
                onClick = {
                    if (!isSelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onItemSelected(item)
                },
                shape = shape,
                color = containerColor,
                contentColor = contentColor,
                border = border,
                interactionSource = interactionSource,
                modifier = itemMod
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val itemIcon = iconProvider?.invoke(item)
                    if (isSelected && showCheckmarkWhenSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    } else if (itemIcon != null) {
                        Icon(
                            imageVector = itemIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = labelProvider(item),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * M3 Expressive Split Button（分離式雙段按鈕）：
 * 左側執行主要動作，右側獨立圓角按鈕展開相關次要選單，展開時箭頭以 defaultSpatial 彈簧旋轉 180° 並形變為正圓。
 */
@Composable
fun ExpressiveSplitButton(
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    expanded: Boolean,
    onToggleMenu: () -> Unit,
    menuContentDescription: String,
    modifier: Modifier = Modifier,
    primaryEnabled: Boolean = true,
    tonal: Boolean = true,
    primaryTag: String? = null,
    trailingTag: String? = null,
    dropdownMenuContent: @Composable () -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motion.defaultSpatialSpec(),
        label = "split_btn_rotation"
    )
    val trailingInnerCorner by animateDpAsState(
        targetValue = if (expanded) 22.dp else 6.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "split_btn_trailing_corner"
    )

    val containerColor = if (tonal) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }
    val contentColor = if (tonal) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onPrimaryClick,
            enabled = primaryEnabled,
            shape = RoundedCornerShape(
                topStart = 22.dp,
                bottomStart = 22.dp,
                topEnd = 6.dp,
                bottomEnd = 6.dp
            ),
            color = if (primaryEnabled) containerColor else containerColor.copy(alpha = 0.42f),
            contentColor = if (primaryEnabled) contentColor else contentColor.copy(alpha = 0.45f),
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .then(primaryTag?.let { Modifier.testTag(it) } ?: Modifier)
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = primaryIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }

        Box {
            Surface(
                onClick = onToggleMenu,
                shape = RoundedCornerShape(
                    topStart = trailingInnerCorner,
                    bottomStart = trailingInnerCorner,
                    topEnd = 22.dp,
                    bottomEnd = 22.dp
                ),
                color = if (expanded) MaterialTheme.colorScheme.primary else containerColor,
                contentColor = if (expanded) MaterialTheme.colorScheme.onPrimary else contentColor,
                modifier = Modifier
                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    .then(trailingTag?.let { Modifier.testTag(it) } ?: Modifier)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = menuContentDescription,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = arrowRotation }
                    )
                }
            }
            dropdownMenuContent()
        }
    }
}

/**
 * M3 Expressive 原地刪除確認共用元件（Inline Delete Action）：
 * 統一總覽銀行列、帳本分期卡片、工具設定銀行列與銀行管理彈窗的刪除確認互動，
 * 搭配 fastEffectsSpec 滑順淡入淡出，避免各頁面重複撰寫 AnimatedContent 與按鈕樣式。
 */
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
        label = "expressive_inline_delete",
        modifier = modifier
    ) { confirming ->
        if (confirming) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveButton(
                    onClick = onCancelDelete,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                ExpressiveButton(
                    onClick = onConfirmDelete,
                    variant = ExpressiveButtonVariant.DANGER,
                    size = ExpressiveButtonSize.SMALL,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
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
                ExpressiveIconButton(
                    onClick = onRequestDelete,
                    icon = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.ledger_delete),
                    style = ExpressiveIconButtonStyle.DANGER_TONAL,
                    visualSize = 38.dp,
                    iconSize = 18.dp,
                    modifier = deleteButtonTag?.let { Modifier.testTag(it) } ?: Modifier
                )
            }
        }
    }
}
