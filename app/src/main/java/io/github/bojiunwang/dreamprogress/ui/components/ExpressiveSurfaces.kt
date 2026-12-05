package io.github.bojiunwang.dreamprogress.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreamprogress.ui.theme.motionScheme

/**
 * 檔案層級：UI / Material Design 3 Expressive 容器、表單與展示元件庫（ExpressiveSurfaces）
 * 套用模式：Composite Pattern + Shared Design System Kit
 *
 * 為什麼這樣設計（Why）：
 * 將卡片、次級色階面板、彈窗外框、膠囊徽章、統一表單輸入框、搜尋列、Expressive 帶勾選圖示開關
 * 與端點停駐進度條拆分為獨立檔案，維持單檔精簡（< 450 行）並確保全 App 容器層次與輸入元件完全共用。
 */

/**
 * M3 Expressive 高對比層級卡片：
 * 採用 surfaceContainerLow 色階與 26.dp 圓潤大圓角呈現乾淨層次。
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
 * M3 Expressive 巢狀次級色階面板（Surface Panel）：
 * 用於 ExpressiveCard 或彈窗內的子區塊、清單項目列與分區容器，統一圓角（20.dp）與 Tonal 層級。
 */
@Composable
fun ExpressiveSurfacePanel(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    cornerRadius: Dp = 20.dp,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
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
 * M3 Expressive 統一彈窗外框容器：
 * 集中管理全 App 彈窗的 32.dp 大圓角、surfaceContainerHigh 高層級底色與柔和輪廓邊框。
 */
@Composable
fun ExpressiveDialogSurface(
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(22.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = shadowElevation,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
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
 * M3 Expressive 膠囊徽章（Pill Badge）：
 * 統一總覽、帳本卡片、圖表與慶祝彈窗的狀態標籤與膠囊數值外觀。
 */
@Composable
fun ExpressiveBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    textStyle: TextStyle = MaterialTheme.typography.labelMedium,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = contentColor,
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 4.dp,
    onClick: (() -> Unit)? = null
) {
    val badgeContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingIconTint,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = textStyle,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier
        ) {
            badgeContent()
        }
    } else {
        Surface(
            shape = RoundedCornerShape(50),
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier
        ) {
            badgeContent()
        }
    }
}

/**
 * M3 Expressive 統一表單輸入框：
 * 採用高辨識度 `surfaceContainerLowest` 填色搭配 `18.dp` 圓角與柔和 `outlineVariant` 未聚焦外框，
 * 確保在明亮模式與深色模式下的表單欄位與背景拉開清晰對比。
 */
@Composable
fun ExpressiveTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = LocalTextStyle.current,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        readOnly = readOnly,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    )
}

/**
 * M3 Expressive 膠囊搜尋列：
 * 統一 50% 膠囊圓角、清晰表面對比與 `ExpressiveIconButton` 清除動作。
 */
@Composable
fun ExpressiveSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearContentDescription: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                ExpressiveIconButton(
                    onClick = { onQueryChange("") },
                    icon = Icons.Default.Close,
                    contentDescription = clearContentDescription,
                    style = ExpressiveIconButtonStyle.STANDARD,
                    visualSize = 36.dp,
                    iconSize = 18.dp
                )
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * M3 Expressive 開關元件：
 * 依照官方 Material Design 3 規範於開啟狀態的滑塊內嵌勾選圖示，提升狀態掃描辨識度。
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else null,
        modifier = modifier
    )
}

/**
 * M3 Expressive 面板開關列：
 * 將標題、選填副標與 `ExpressiveSwitch` 包裝於統一的 `ExpressiveSurfacePanel` 中。
 */
@Composable
fun ExpressiveSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    switchModifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    ExpressiveSurfacePanel(
        modifier = modifier,
        containerColor = containerColor,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = switchModifier
            )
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

        val trackStart = if (activeW > 0f) (activeW + gap).coerceAtMost(size.width) else 0f
        val trackW = (size.width - trackStart).coerceAtLeast(0f)
        if (trackW > 0f) {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(trackStart, 0f),
                size = Size(trackW, h),
                cornerRadius = CornerRadius(radius, radius)
            )
            if (animatedProgress < 0.98f) {
                drawCircle(
                    color = activeColor,
                    radius = (h * 0.24f).coerceAtLeast(2.dp.toPx()),
                    center = Offset(size.width - radius, radius)
                )
            }
        }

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
