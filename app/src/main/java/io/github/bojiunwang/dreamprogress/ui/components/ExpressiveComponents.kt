package io.github.bojiunwang.dreamprogress.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreamprogress.R

/**
 * 檔案層級：UI / 官方 Material Design 3 Expressive 互動元件封裝層
 * 套用模式：Facade Pattern（統一委派給官方 Material 3 Expressive 元件）
 * 原生 API：ButtonDefaults.shapes()、IconButtonDefaults.shapes()、ToggleButton、
 *           ButtonGroupDefaults.connectedLeading/Middle/TrailingButtonShapes()、
 *           ButtonGroupDefaults.ConnectedSpaceBetween、FloatingActionButton、FilterChip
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
    SMALL(40.dp, 16.dp, 16.dp),
    MEDIUM(44.dp, 20.dp, 18.dp),
    LARGE(52.dp, 24.dp, 20.dp)
}

/**
 * 官方 Material 3 Expressive 按鈕（啟用官方 ButtonDefaults.shapes() 按壓形變動效）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val effectivePadding = contentPadding ?: ButtonDefaults.ContentPadding
    val sizedModifier = modifier.defaultMinSize(minHeight = size.minHeight)
    val expressiveShapes = ButtonDefaults.shapes()

    when (variant) {
        ExpressiveButtonVariant.FILLED -> Button(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            contentPadding = effectivePadding,
            modifier = sizedModifier,
            content = content
        )

        ExpressiveButtonVariant.TONAL -> FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            contentPadding = effectivePadding,
            modifier = sizedModifier,
            content = content
        )

        ExpressiveButtonVariant.OUTLINED -> OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            contentPadding = effectivePadding,
            modifier = sizedModifier,
            content = content
        )

        ExpressiveButtonVariant.DANGER -> Button(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            contentPadding = effectivePadding,
            modifier = sizedModifier,
            content = content
        )

        ExpressiveButtonVariant.TEXT -> TextButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            contentPadding = contentPadding ?: ButtonDefaults.TextButtonContentPadding,
            modifier = sizedModifier,
            content = content
        )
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
    visualSize: Dp = 40.dp,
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

        ExpressiveIconButtonStyle.OUTLINED -> OutlinedIconButton(
            onClick = onClick,
            enabled = enabled,
            shapes = expressiveShapes,
            modifier = modifier,
            content = iconContent
        )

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
 * 官方 Material 3 Expressive FloatingActionButton（繼承 MaterialExpressiveTheme 預設外觀）。
 */
@Composable
fun ExpressiveFab(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}

/**
 * 官方 Material 3 FilterChip。
 */
@Composable
fun ExpressiveSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCheckmark: Boolean = true
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = if (selected && showCheckmark) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
            }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        ),
        modifier = modifier
    )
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
    onElevatedSurface: Boolean = false
) {
    if (items.isEmpty()) return

    val rowModifier = if (equalWeights) {
        modifier.fillMaxWidth()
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
                .semantics { role = Role.RadioButton }
                .let { mod -> if (equalWeights) mod.weight(1f) else mod }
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
                        modifier = Modifier.size(ToggleButtonDefaults.IconSize)
                    )
                    Spacer(modifier = Modifier.width(ToggleButtonDefaults.IconSpacing))
                }
                Text(
                    text = labelProvider(item),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false
                )
            }

            // 直接建構 ToggleButtonColors 以同時相容 Material3 1.5.0-alpha17 (toggleButtonColors) 與 1.5.0 正式版 (colors)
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
                    colors = buttonColors,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = baseModifier,
                    content = buttonContent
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
