package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 檔案層級：UI / Material 3 1.5.0（SDK 37）API 相容轉接層
 * 套用模式：Adapter Pattern（依 Gradle `useSdk37` 切換實作）
 *
 * 為什麼這樣設計（Why）：
 * Material 3 1.5.0 正式版將 `ListItem(headlineContent = ...)` 與 `rememberModalBottomSheetState`
 * 標記為 deprecated，改用 trailing `content` 版 `ListItem` 與統一版 `rememberBottomSheetState`。
 * 透過獨立 sourceDir 轉接，讓 SDK 37 CI 建置完全採用無警告的新 API，同時不破壞 SDK 36.1 的
 * `1.5.0-alpha17` 開發預覽環境。
 */
@Composable
internal fun M3CompatListItem(
    headline: @Composable () -> Unit,
    modifier: Modifier,
    supporting: (@Composable () -> Unit)?,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    colors: ListItemColors
) {
    ListItem(
        modifier = modifier,
        supportingContent = supporting,
        leadingContent = leading,
        trailingContent = trailing,
        colors = colors,
        content = headline
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberCompatModalBottomSheetState(
    skipPartiallyExpanded: Boolean,
    confirmValueChange: (SheetValue) -> Boolean
): SheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = if (skipPartiallyExpanded) {
        setOf(SheetValue.Hidden, SheetValue.Expanded)
    } else {
        setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded)
    },
    confirmValueChange = confirmValueChange
)
