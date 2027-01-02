package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.LocalIsDarkTheme
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import kotlinx.coroutines.flow.collectLatest

/**
 * 檔案層級：UI / 官方 Material Design 3 Expressive 容器、輸入框、開關、波浪進度條與自適應表單容器封裝層
 * 套用模式：Facade Pattern（官方 Card / Surface / ModalBottomSheet / BasicAlertDialog / OutlinedTextField /
 *           Switch / LinearWavyProgressIndicator）
 *
 * 為什麼這樣設計（Why）：
 * 統一提供 [ExpressiveAdaptiveFormSheet] 與 [DiscardFormChangesDialog]，讓全站四大表單在手機／平板皆擁有一致的
 * 滑出體驗與兩段式防誤關保護（空表單輕滑即關，有未儲存內容則停用下滑手勢並彈出放棄確認框）。
 */

/**
 * 主內容卡片統一圓角權杖（20.dp）：搭配內層 `MaterialTheme.shapes.medium`（12.dp）面板形成同心圓角。
 */
val ExpressiveCardShape: Shape = RoundedCornerShape(20.dp)

/**
 * Hero 卡片內嵌子面板的霜白／暗霜半透明底色（淺色 80% / 深色 72%），統一三頁對比度與層次。
 */
@Composable
@ReadOnlyComposable
fun expressiveHeroSubPanelColor(): Color {
    val alpha = if (LocalIsDarkTheme.current) 0.72f else 0.80f
    return MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = alpha)
}

/**
 * Hero 卡片內狀態徽章的霜白／暗霜半透明底色（淺色 86% / 深色 82%），避免各頁各自寫死不同透明度。
 */
@Composable
@ReadOnlyComposable
fun expressiveHeroBadgeColor(): Color {
    val alpha = if (LocalIsDarkTheme.current) 0.82f else 0.86f
    return MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = alpha)
}

/**
 * 共用 Material 3 Expressive 主視覺 Hero 容器（外框 `extraLarge` 28.dp、預設內距 20.dp、雙層徑向柔光）。
 *
 * 為什麼這樣設計（Why）：
 * 總覽、愛心公益與築巢進度原本各自手寫 `Surface` + `Canvas`，導致圓角、內距與柔光強度分歧。
 * 統一抽出後，三頁皆能維持相同的 Expressive 主視覺比例與深淺色適配，只需傳入對應語意色角色。
 */
@Composable
fun ExpressiveHeroCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    glowPrimaryColor: Color = MaterialTheme.colorScheme.primary,
    glowSecondaryColor: Color = MaterialTheme.colorScheme.tertiary,
    showRadialGlow: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (showRadialGlow) {
                // 使用 drawWithCache 預建徑向漸層筆刷，避免每次重繪重複配置 Brush 物件
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithCache {
                            val primaryCenter = Offset(size.width * 0.88f, size.height * 0.14f)
                            val primaryRadius = size.width * 0.55f
                            val primaryBrush = Brush.radialGradient(
                                colors = listOf(glowPrimaryColor.copy(alpha = 0.22f), Color.Transparent),
                                center = primaryCenter,
                                radius = primaryRadius
                            )
                            val secondaryCenter = Offset(size.width * 0.10f, size.height * 0.92f)
                            val secondaryRadius = size.width * 0.42f
                            val secondaryBrush = Brush.radialGradient(
                                colors = listOf(glowSecondaryColor.copy(alpha = 0.14f), Color.Transparent),
                                center = secondaryCenter,
                                radius = secondaryRadius
                            )
                            onDrawBehind {
                                drawCircle(brush = primaryBrush, radius = primaryRadius, center = primaryCenter)
                                drawCircle(brush = secondaryBrush, radius = secondaryRadius, center = secondaryCenter)
                            }
                        }
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Hero 卡片專用狀態徽章（統一使用 [expressiveHeroBadgeColor]、`labelMedium` 與 `10×5dp` 內距）。
 */
@Composable
fun ExpressiveHeroBadge(
    text: String,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = contentColor,
    onClick: (() -> Unit)? = null
) {
    ExpressiveBadge(
        text = text,
        modifier = modifier,
        containerColor = expressiveHeroBadgeColor(),
        contentColor = contentColor,
        textStyle = MaterialTheme.typography.labelMedium,
        leadingIcon = leadingIcon,
        leadingIconTint = leadingIconTint,
        horizontalPadding = 10.dp,
        verticalPadding = 5.dp,
        onClick = onClick
    )
}

/**
 * 官方 Material 3 Card（預設採 20.dp [ExpressiveCardShape] 與五階色階；支援可選點擊互動）。
 */
@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: Shape? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val resolvedShape = shape ?: ExpressiveCardShape
    val colors = CardDefaults.cardColors(
        containerColor = containerColor,
        contentColor = contentColor
    )
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = resolvedShape,
            colors = colors,
            border = border
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = resolvedShape,
            colors = colors,
            border = border
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * 官方 Material 3 次級色階卡片面板（預設採用 MaterialTheme.shapes.medium，可依層級傳入 shapes.large 等形狀權杖）。
 */
@Composable
fun ExpressiveSurfacePanel(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: Shape = MaterialTheme.shapes.medium,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        border = border
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * 官方 Material 3 Dialog 容器（採用 AlertDialogDefaults.shape、containerColor 與 TonalElevation）。
 * 預設加上 `maxWidth = 560.dp`，避免平板或展開摺疊機上 `usePlatformDefaultWidth = false` 之彈窗拉成全寬。
 */
@Composable
fun ExpressiveDialogSurface(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 560.dp,
    shadowElevation: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = AlertDialogDefaults.TonalElevation,
        shadowElevation = shadowElevation,
        modifier = modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * 區段標題列：官方圖示容器與 Material 3 Expressive Typography 層級。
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
                    .clip(MaterialTheme.shapes.medium)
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
                    maxLines = if (trailing != null) 2 else 1,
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
 * 狀態標籤徽章（使用官方 MaterialTheme.shapes.small）。
 *
 * 可點擊（[onClick] 非 null）時改用官方 Expressive XS 按鈕：developer.android.com chip 文件
 * （"Assist and suggestion chips"）說明 Assist／Suggestion Chip 在 M3 Expressive 已併入 Expressive Button，
 * 所以互動版不用 AssistChip，而用 `ButtonDefaults.*For(ExtraSmallContainerHeight)` 推導內距、形狀、字級與圖示。
 * 因此互動版的 [textStyle]、[horizontalPadding]、[verticalPadding] 不生效（一律由官方 Button 規格決定）；
 * 這三個參數只作用於純顯示版。純顯示版維持 Surface，因為 M3 沒有對應的「狀態膠囊」元件。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    if (onClick != null) {
        val size = ExpressiveButtonSize.EXTRA_SMALL
        val height = size.containerHeight()
        Button(
            onClick = onClick,
            shapes = ButtonDefaults.shapesFor(height),
            colors = ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = leadingIcon != null),
            modifier = modifier.heightIn(min = height)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingIconTint,
                    modifier = Modifier.size(size.iconSize())
                )
                Spacer(modifier = Modifier.width(size.iconSpacing()))
            }
            Text(
                text = text,
                style = ButtonDefaults.textStyleFor(height),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier
        ) {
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
    }
}

/**
 * 官方標準 Material 3 `OutlinedTextField(state)`（TextFieldState 版，取代已 deprecated 的字串版 overload）。
 * 預設採用 `TextFieldLabelPosition.Above()` 將標籤置於邊框上方外部，避免長標題或兩行以上標籤在並排欄位被截斷；
 * 維持外部 `value` / `onValueChange` 介面不變，內部以 `TextFieldState` 雙向同步，讓既有表單呼叫端無痛升級。
 */
@Composable
fun ExpressiveTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    labelPosition: TextFieldLabelPosition = TextFieldLabelPosition.Above(),
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = LocalTextStyle.current,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    supportingText: String? = null
) {
    val textFieldState = rememberTextFieldState(initialText = value)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    // 外部狀態主動變更（如重設表單、切換編輯項目）時同步進 TextFieldState
    LaunchedEffect(value) {
        if (textFieldState.text.toString() != value) {
            textFieldState.setTextAndPlaceCursorAtEnd(value)
        }
    }
    // 使用者輸入時通知外部；若外部 onValueChange 過濾或截斷輸入導致 value 未更新，下一幀回寫外部權威值
    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .collectLatest { latest ->
                if (latest != currentValue) {
                    currentOnValueChange(latest)
                    withFrameNanos { }
                    if (textFieldState.text.toString() != currentValue) {
                        textFieldState.setTextAndPlaceCursorAtEnd(currentValue)
                    }
                }
            }
    }

    OutlinedTextField(
        state = textFieldState,
        labelPosition = labelPosition,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let {
            {
                // 強制單行輸入框的 placeholder 不得換行，多行輸入框亦不超過 minLines，
                // 避免全專案任一輸入框因長提示文字撐高、導致並排欄位高低不一。
                Text(
                    text = it,
                    maxLines = if (singleLine) 1 else minLines.coerceAtLeast(1),
                    softWrap = !singleLine,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        lineLimits = if (singleLine) {
            TextFieldLineLimits.SingleLine
        } else {
            TextFieldLineLimits.MultiLine(
                minHeightInLines = minLines,
                maxHeightInLines = maxLines
            )
        },
        readOnly = readOnly,
        enabled = enabled,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        modifier = modifier
    )
}

/**
 * 官方 Material 3 `ListItem` 的清單列封裝（取代 Card + Row 手拼）。
 *
 * 為什麼用 ListItem（Why）：leading / headline / supporting / trailing 四個 slot 由官方負責
 * 對齊、最小高度與單雙行間距，之後 M3 規格調整時自動跟上；非互動列用不帶 onClick 的 overload，
 * 動作（刪除、編輯）留在 trailing 內各自的按鈕，TalkBack 不會多出一個無作用的可點目標。
 *
 * 透過 [M3CompatListItem] 統一封裝 Material 3 1.6 無棄用警告之 `ListItem(..., content = ...)` 簽章。
 */
@Composable
fun ExpressiveListRow(
    headline: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    shape: Shape = MaterialTheme.shapes.medium
) {
    M3CompatListItem(
        headline = headline,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape),
        supporting = supporting,
        leading = leading,
        trailing = trailing,
        colors = ListItemDefaults.colors(containerColor = containerColor)
    )
}

/**
 * Material 3 Expressive 膠囊即時搜尋列（基於官方 `TextField(state)` + `SearchBarDefaults` 外觀設計語彙）。
 *
 * 為什麼不用單獨收合態的 `SearchBar(state)` + `SearchBarDefaults.InputField`（Why）：
 * 在 Material 3 狀態式 `SearchBar` API 中，收合態的 `SearchBar` 是用來觸發展開全螢幕／停靠式
 * `Expanded*SearchBar` 的入口，缺乏展開容器時 `SearchBarDefaults.InputField` 會攔截焦點並清除 Focus，
 * 導致使用者點擊搜尋欄無法叫出軟鍵盤。此處只需即時篩選下方清單，因此改用標準 `TextField(state)`
 * 套用官方 `SearchBarDefaults.inputFieldShape`、`InputFieldHeight` 與無底線色盤，點擊立即聚焦並彈出鍵盤。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearContentDescription: String,
    modifier: Modifier = Modifier
) {
    val textFieldState = rememberTextFieldState(initialText = query)
    val currentQuery by rememberUpdatedState(query)
    val currentOnQueryChange by rememberUpdatedState(onQueryChange)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(query) {
        if (textFieldState.text.toString() != query) {
            textFieldState.setTextAndPlaceCursorAtEnd(query)
        }
    }
    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { latest ->
                if (latest != currentQuery) {
                    currentOnQueryChange(latest)
                }
            }
    }

    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    TextField(
        state = textFieldState,
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = SearchBarDefaults.inputFieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            disabledContainerColor = containerColor,
            errorContainerColor = containerColor,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = {
            focusManager.clearFocus()
            keyboardController?.hide()
        },
        placeholder = {
            // 限制搜尋列提示為單行截斷，避免窄螢幕或大字體時撐高搜尋列
            Text(
                text = placeholder,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null
            )
        },
        trailingIcon = {
            if (textFieldState.text.isNotEmpty()) {
                IconButton(
                    onClick = {
                        textFieldState.clearText()
                        currentOnQueryChange("")
                    },
                    shapes = IconButtonDefaults.shapes()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = clearContentDescription
                    )
                }
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SearchBarDefaults.InputFieldHeight)
    )
}

/**
 * 官方標準 Material 3 Switch。
 * 放在 `toggleable(role = Role.Switch)` 的整列內時傳 `onCheckedChange = null`，
 * 由外層列統一提供標籤與狀態語意（TalkBack 才讀得到標題）。
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier
    )
}

/**
 * 面板開關列：使用官方 Card 與官方 Switch。
 */
@Composable
fun ExpressiveSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    switchModifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    shape: Shape = MaterialTheme.shapes.medium
) {
    ExpressiveSurfacePanel(
        // 整列可點：標題 + 狀態合併成單一 Switch 語意節點
        // clip 必須在 toggleable 之前，ripple 才會被圓角裁切
        modifier = modifier.clip(shape).toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = onCheckedChange
        ),
        containerColor = containerColor,
        shape = shape,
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
                onCheckedChange = null,
                modifier = switchModifier
            )
        }
    }
}

/**
 * 官方 Material 3 Expressive LinearWavyProgressIndicator（內建動態波浪進度、末端停駐點與自動平滑過渡）。
 * 在 0%／100% 或系統啟用減少動態（`MaterialTheme.reducedMotion`）時自動收平波浪振幅，兼顧省電與視覺俐落度；
 * 若呼叫端已自行以 `animateFloatAsState` 平滑數值，可傳入 `animate = false` 避免雙層動畫延遲。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLinearProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    animate: Boolean = true
) {
    val clamped = progress.coerceIn(0f, 1f)
    val reducedMotion = MaterialTheme.reducedMotion
    // 維持 animateFloatAsState 無條件呼叫以確保 Compose Slot Table 穩定，減少動態或呼叫端自管動畫時直接取值
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
        label = "linear_wavy_progress"
    )
    val effectiveProgress = if (animate && !reducedMotion) animatedProgress else clamped

    LinearWavyProgressIndicator(
        progress = { effectiveProgress },
        modifier = modifier.fillMaxWidth(),
        color = activeColor,
        trackColor = trackColor,
        amplitude = { p ->
            if (reducedMotion || p <= 0.001f || p >= 0.999f) 0f
            else WavyProgressIndicatorDefaults.indicatorAmplitude(p)
        },
        waveSpeed = if (reducedMotion) 0.dp else WavyProgressIndicatorDefaults.LinearDeterminateWavelength
    )
}

/**
 * 不確定進度版 M3 Expressive 線性進度條：遵守 `MaterialTheme.reducedMotion`（減少動態時收平波浪振幅）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveIndeterminateProgressBar(
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    val reducedMotion = MaterialTheme.reducedMotion
    LinearWavyProgressIndicator(
        modifier = modifier.fillMaxWidth(),
        color = activeColor,
        trackColor = trackColor,
        amplitude = if (reducedMotion) 0f else 1f,
        waveSpeed = if (reducedMotion) 0.dp else WavyProgressIndicatorDefaults.LinearIndeterminateWavelength
    )
}

/**
 * 全站共用的自適應表單工作表容器（統一小帳、夢想分期、愛心公益與築巢房貸四大表單體驗）。
 *
 * 為什麼這樣設計（Why）：
 * 1. 手機窄螢幕（`screenWidthDp < 600`）一律採 M3 Expressive `ModalBottomSheet` 滑出呈現，
 *    平板／展開摺疊機自動切換為置中 `BasicAlertDialog` + [ExpressiveDialogSurface]，避免四大表單互動割裂。
 * 2. 兩段式防誤關保護：
 *    - 尚無任何輸入或異動（`isDirty == false`）：維持輕滑即關、點擊「×／取消」或系統返回直接關閉的俐落手感。
 *    - 已有未儲存內容（`isDirty == true`）：立刻關閉工作表下滑手勢（`sheetGesturesEnabled = false`）並隱藏拖曳手把，
 *      徹底杜絕長表單捲動時被誤滑關閉；同時攔截系統返回、外部遮罩點擊與表單內的 `requestDismiss()`，
 *      改彈出正向語氣的 [DiscardFormChangesDialog] 讓使用者明確決定「繼續編輯」或「放棄離開」。
 *
 * @param onDismiss 使用者確認放棄或空表單關閉時的實際關閉回呼
 * @param isDirty 表單是否已有未儲存的新輸入或異動
 * @param sheetTestTag 供自動化測試辨識此表單容器的 `testTag`
 * @param fullBleedContent true 時由內層內容自理左右邊距與停駐底部列（例如小帳計算機面板）
 * @param showDragHandle 空表單狀態下是否顯示官方拖曳手把；進入 `isDirty` 鎖定態時自動隱藏手把以維持誠實視覺提示
 * @param sheetHeightFraction 標準表單在手機工作表的固定高度比例，避免欄位展開收合造成跳動
 * @param wideDialogHeight 寬螢幕對話框高度
 * @param contentWindowInsets 底部工作表系統安全區域設定
 * @param content 表單內容；內建接收 `requestDismiss` 回呼供右上角「×」與底部「取消」按鈕直接呼叫
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveAdaptiveFormSheet(
    onDismiss: () -> Unit,
    isDirty: Boolean,
    modifier: Modifier = Modifier,
    sheetTestTag: String? = null,
    fullBleedContent: Boolean = false,
    showDragHandle: Boolean = true,
    sheetHeightFraction: Float = 0.88f,
    wideDialogHeight: Dp = 660.dp,
    contentWindowInsets: @Composable () -> WindowInsets = { WindowInsets(0) },
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit
) {
    val isCompact = LocalConfiguration.current.screenWidthDp < 600
    val dirtyState = rememberUpdatedState(isDirty)
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val requestDismiss: () -> Unit = {
        if (dirtyState.value) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    val taggedModifier = if (sheetTestTag != null) {
        modifier.testTag(sheetTestTag)
    } else {
        modifier
    }

    if (isCompact) {
        val sheetState = rememberCompatModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { targetValue ->
                if (targetValue == SheetValue.Hidden && dirtyState.value) {
                    showDiscardConfirm = true
                    false
                } else {
                    true
                }
            }
        )
        ModalBottomSheet(
            onDismissRequest = requestDismiss,
            sheetState = sheetState,
            sheetGesturesEnabled = !isDirty,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            dragHandle = when {
                showDragHandle && !isDirty -> {
                    { BottomSheetDefaults.DragHandle() }
                }
                showDragHandle -> {
                    // 鎖定下滑手勢時移除可拖曳視覺手把但保留頂部呼吸留白
                    { Spacer(modifier = Modifier.height(16.dp)) }
                }
                else -> null
            },
            contentWindowInsets = contentWindowInsets,
            modifier = taggedModifier
        ) {
            if (fullBleedContent) {
                content(requestDismiss)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(sheetHeightFraction)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                ) {
                    content(requestDismiss)
                }
            }
        }
    } else {
        BasicAlertDialog(
            onDismissRequest = requestDismiss,
            properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false),
            modifier = taggedModifier
        ) {
            ExpressiveDialogSurface(
                modifier = Modifier
                    .padding(16.dp)
                    .height(wideDialogHeight)
                    .imePadding(),
                contentPadding = if (fullBleedContent) PaddingValues(0.dp) else PaddingValues(24.dp)
            ) {
                content(requestDismiss)
            }
        }
    }

    if (showDiscardConfirm) {
        DiscardFormChangesDialog(
            onKeepEditing = { showDiscardConfirm = false },
            onDiscard = {
                showDiscardConfirm = false
                onDismiss()
            }
        )
    }
}

/**
 * 全站共用的「放棄未儲存變更」確認對話框（M3 Expressive 按鈕與正向不責備文案）。
 *
 * 為什麼抽離內層 [DiscardFormChangesDialogContent]（Why）：
 * `layoutlib` 靜態預覽無法合成 `BasicAlertDialog` 獨立 Window（直接預覽會出全黑圖）；
 * 拆分後正式彈窗與雙語 `@Preview` 100% 共用同一份版面實作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscardFormChangesDialog(
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit
) {
    BasicAlertDialog(
        onDismissRequest = onKeepEditing,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.testTag("form_discard_confirm_dialog")
    ) {
        DiscardFormChangesDialogContent(
            onKeepEditing = onKeepEditing,
            onDiscard = onDiscard
        )
    }
}

@Composable
internal fun DiscardFormChangesDialogContent(
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier
) {
    ExpressiveDialogSurface(modifier = modifier.padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(R.string.form_discard_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.form_discard_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveButton(
                onClick = onKeepEditing,
                variant = ExpressiveButtonVariant.TEXT,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier.testTag("form_discard_keep_btn")
            ) {
                Text(stringResource(R.string.form_discard_keep_editing))
            }
            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveButton(
                onClick = onDiscard,
                variant = ExpressiveButtonVariant.DANGER,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier.testTag("form_discard_confirm_btn")
            ) {
                Text(stringResource(R.string.form_discard_confirm))
            }
        }
    }
}

@Preview(name = "DiscardFormChanges ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DiscardFormChangesDialogPreviewZh() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(vertical = 24.dp)) {
                DiscardFormChangesDialogContent(onKeepEditing = {}, onDiscard = {})
            }
        }
    }
}

@Preview(name = "DiscardFormChanges EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DiscardFormChangesDialogPreviewEn() {
    InstallmentLedgerTheme(language = AppLanguage.EN, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(vertical = 24.dp)) {
                DiscardFormChangesDialogContent(onKeepEditing = {}, onDiscard = {})
            }
        }
    }
}

/**
 * 全站共用的彈窗／工作表標題列（正圓形圖示容器補金＋標題＋選配副標＋右上角關閉鈕）。
 */
@Composable
fun ExpressiveModalHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    closeTestTag: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingActions: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (leadingContent != null) {
                leadingContent()
            } else if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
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
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (trailingActions != null) {
                trailingActions()
            }
            ExpressiveIconButton(
                onClick = onClose,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_close),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = closeTestTag?.let { Modifier.testTag(it) } ?: Modifier
            )
        }
    }
}

/**
 * 全站共用的表單底部操作列（固定 `liveRegion` 錯誤訊息槽＋分隔線＋取消／確認膠囊按鈕）。
 */
@Composable
fun ExpressiveFormFooter(
    cancelText: String,
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    errorMessage: String? = null,
    cancelTestTag: String? = null,
    confirmTestTag: String? = null,
    leadingAction: (@Composable () -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingAction != null) {
                leadingAction()
                Spacer(modifier = Modifier.weight(1f))
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            ExpressiveButton(
                onClick = onCancel,
                variant = ExpressiveButtonVariant.TEXT,
                size = ExpressiveButtonSize.SMALL,
                modifier = cancelTestTag?.let { Modifier.testTag(it) } ?: Modifier
            ) {
                Text(cancelText)
            }
            ExpressiveButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                modifier = confirmTestTag?.let { Modifier.testTag(it) } ?: Modifier
            ) {
                Text(confirmText)
            }
        }
    }
}

/**
 * 全站共用的確認對話框（`BasicAlertDialog` + `ExpressiveDialogSurface` + 內層 `*Content` 供預覽共用）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false,
    dialogTestTag: String? = null,
    confirmTestTag: String? = null,
    cancelTestTag: String? = null
) {
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false),
        modifier = dialogTestTag?.let { Modifier.testTag(it) } ?: Modifier
    ) {
        ExpressiveConfirmDialogContent(
            title = title,
            message = message,
            confirmText = confirmText,
            cancelText = cancelText,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            isDestructive = isDestructive,
            confirmTestTag = confirmTestTag,
            cancelTestTag = cancelTestTag
        )
    }
}

@Composable
internal fun ExpressiveConfirmDialogContent(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false,
    confirmTestTag: String? = null,
    cancelTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    ExpressiveDialogSurface(modifier = modifier.padding(horizontal = 24.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveButton(
                onClick = onDismiss,
                variant = ExpressiveButtonVariant.TEXT,
                size = ExpressiveButtonSize.SMALL,
                modifier = cancelTestTag?.let { Modifier.testTag(it) } ?: Modifier
            ) {
                Text(cancelText)
            }
            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveButton(
                onClick = onConfirm,
                variant = if (isDestructive) ExpressiveButtonVariant.DANGER else ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                modifier = confirmTestTag?.let { Modifier.testTag(it) } ?: Modifier
            ) {
                Text(confirmText)
            }
        }
    }
}

/**
 * 全站共用的空狀態卡片（明確區分「尚無資料新手導引」與「篩選無符合結果＋清除篩選」）。
 */
@Composable
fun ExpressiveEmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    primaryActionText: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (primaryActionText != null && onPrimaryAction != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (secondaryActionText != null && onSecondaryAction != null) {
                        ExpressiveButton(
                            onClick = onSecondaryAction,
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.SMALL
                        ) {
                            Text(secondaryActionText)
                        }
                    }
                    ExpressiveButton(
                        onClick = onPrimaryAction,
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL
                    ) {
                        Text(primaryActionText)
                    }
                }
            }
        }
    }
}
