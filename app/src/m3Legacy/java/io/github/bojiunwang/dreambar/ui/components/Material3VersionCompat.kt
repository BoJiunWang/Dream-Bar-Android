package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 檔案層級：UI / Material 3 1.5.0-alpha17（SDK 36.1）API 相容轉接層
 * 套用模式：Adapter Pattern（依 Gradle `useSdk37` 切換實作）
 *
 * 為什麼這樣設計（Why）：
 * 在 SDK 36.1 環境使用 `material3:1.5.0-alpha17` 時，非互動 `ListItem(..., content = ...)` 與
 * `rememberBottomSheetState` 尚未納入；此轉接層在 `useSdk37=false` 時提供對等實作，確保雙 SDK
 * 皆零錯誤、零警告編譯。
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
        headlineContent = headline,
        modifier = modifier,
        supportingContent = supporting,
        leadingContent = leading,
        trailingContent = trailing,
        colors = colors
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberCompatModalBottomSheetState(
    skipPartiallyExpanded: Boolean,
    confirmValueChange: (SheetValue) -> Boolean
): SheetState = rememberModalBottomSheetState(
    skipPartiallyExpanded = skipPartiallyExpanded,
    confirmValueChange = confirmValueChange
)
