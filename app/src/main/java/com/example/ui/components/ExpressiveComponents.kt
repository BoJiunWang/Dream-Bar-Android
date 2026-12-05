package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.motionScheme

/**
 * 檔案層級：UI / Material Design 3 Expressive 元件庫（ExpressiveComponents）
 * 套用模式：Composite Pattern + Design System Component Kit
 * 原生 API：MutableInteractionSource、Spring Physics、Accessibility Role Semantics、HapticFeedback
 *
 * 為什麼這樣設計（Why）：
 * Google Material Design 3 Expressive 的核心辨識特徵包含：
 * 1. Shape Morphing（按壓與選取時以物理彈簧改變圓角幾何形狀，從膠囊圓角瞬變為圓潤方角）。
 * 2. Connected Button Groups（取代傳統 SegmentedButton 與鬆散 FilterChip，未選項目彼此貼合、
 *    選中項目彈出成完整膠囊形狀並切換高對比色）。
 * 3. Split Button（主動作與展開選單以 2.dp 間隙連結，右側箭頭伴隨彈簧旋轉與圓角形變）。
 * 4. Tonal Surface Cards 與粗軌端點進度條（Expressive Linear Progress Indicator）。
 * 集中封裝於單一元件庫可確保全 App 手感、無障礙觸控區（≥ 48dp）與動效完全一致。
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
    val restingRadius: Dp,
    val pressedRadius: Dp,
    val horizontalPadding: Dp,
    val iconSize: Dp
) {
    SMALL(40.dp, 20.dp, 10.dp, 14.dp, 16.dp),
    MEDIUM(48.dp, 24.dp, 12.dp, 20.dp, 18.dp),
    LARGE(56.dp, 28.dp, 14.dp, 24.dp, 20.dp)
}

/**
 * M3 Expressive Shape-Morphing 按鈕：
 * 靜止時為飽和膠囊圓角，按壓瞬間以 fastSpatial 彈簧形變為圓潤方角（Squircle）並伴隨微幅縮放。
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
 * 靜止為正圓形，按壓時以物理彈簧 morph 為 12.dp 圓角方塊，確保 ≥ 48dp 無障礙觸控面積。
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
 * M3 Expressive 連結按鈕群組（Connected Button Group）：
 * 官方 M3 Expressive 用於取代傳統 SegmentedButton 與鬆散 FilterChip 的單選控制項。
 * - 相鄰按鈕以 2.dp 間隙緊密連結，首尾為大圓角（22.dp），中間交界為小圓角（6.dp）。
 * - 選中項目透過彈簧動態（fastSpatial）變形為完整膠囊（22.dp 四角全圓），並呈現高對比底色。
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
    showCheckmarkWhenSelected: Boolean = false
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
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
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
 * M3 Expressive 高對比層級卡片：
 * 改用 surfaceContainerLow / surfaceContainer 等色階呈現立體感，配合 26.dp 圓潤大圓角，乾淨無厚重灰影。
 */
@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: RoundedCornerShape = RoundedCornerShape(26.dp),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * M3 Expressive 區段標題列：左側搭配圓潤方角高彩度圖示徽章（Squircle Icon Container），右側可放動作按鈕。
 */
@Composable
fun ExpressiveSectionHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * M3 Expressive 線性進度條（含分段間隙與末端停駐點 Stop Indicator）：
 * 粗圓角軌道搭配物理彈簧推進動畫，還原官方 Material Design 3 Expressive 進度指示器細節。
 */
@Composable
fun ExpressiveLinearProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 10.dp
) {
    val motion = MaterialTheme.motionScheme
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = motion.defaultSpatialSpec(),
        label = "expressive_linear_progress"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val h = size.height
        val radius = h / 2f
        val gap = 4.dp.toPx()
        val activeW = (size.width * animatedProgress).coerceIn(0f, size.width)

        // 未完成軌道區段（與已完成區段保持 4dp 呼吸間隙）
        val trackStart = if (activeW > 0f) (activeW + gap).coerceAtMost(size.width) else 0f
        val trackW = (size.width - trackStart).coerceAtLeast(0f)
        if (trackW > 0f) {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(trackStart, 0f),
                size = Size(trackW, h),
                cornerRadius = CornerRadius(radius, radius)
            )
            // M3 Expressive 末端停駐圓點（Stop Indicator）
            if (animatedProgress < 0.98f) {
                drawCircle(
                    color = activeColor,
                    radius = (h * 0.24f).coerceAtLeast(2.dp.toPx()),
                    center = Offset(size.width - radius, radius)
                )
            }
        }

        // 已完成進度膠囊
        if (activeW > 0f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset.Zero,
                size = Size(activeW.coerceAtLeast(h), h),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
    }
}

/**
 * M3 Expressive 浮動工具列（Floating Toolbar）：
 * 膠囊造型高對比工具列，搭配主畫面捲動或底部快捷操作呈現輕盈懸浮層次。
 */
@Composable
fun ExpressiveFloatingToolbar(
    modifier: Modifier = Modifier,
    vibrant: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val container = if (vibrant) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = if (vibrant) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = container,
        contentColor = contentColor,
        shadowElevation = 6.dp,
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
