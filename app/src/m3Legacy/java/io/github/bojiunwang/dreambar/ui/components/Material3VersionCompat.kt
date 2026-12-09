package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/**
 * 檔案層級：UI / Compose `2026.06.01` 與 Material 3 `1.5.0-alpha17`（SDK 36.1）API 相容轉接層
 * 套用模式：Adapter Pattern（依 Gradle `useSdk37` 切換 `m3Legacy` / `m3Sdk37` sourceSet）
 *
 * 為什麼這樣設計（Why）：
 * AI Studio 環境目前僅提供 Android SDK 36.1，無法編譯要求 `compileSdk 37.2` 的 Compose BOM
 * `2026.12.00` 與 Material 3 `1.6.0-alpha02`。此轉接層在 `useSdk37 = false` 時提供與
 * `m3Sdk37` 完全同名的對等實作（退回標準 `DialogProperties`、`AnimatedVisibility`、
 * 手動 Fade-Through 轉場、`ListItem(headlineContent = ...)` 與 `rememberModalBottomSheetState`），
 * 讓主程式碼保持單一乾淨介面，且雙 SDK 環境皆可無錯編譯。
 */

/**
 * 非互動版 Material 3 `ListItem` 轉接函式（相容 M3 `1.5.0-alpha17` 的 `headlineContent` 參數）。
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

/**
 * ModalBottomSheet 狀態轉接函式（相容 M3 `1.5.0-alpha17` 的 `rememberModalBottomSheetState`）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberCompatModalBottomSheetState(
    skipPartiallyExpanded: Boolean,
    confirmValueChange: (SheetValue) -> Boolean
): SheetState = rememberModalBottomSheetState(
    skipPartiallyExpanded = skipPartiallyExpanded,
    confirmValueChange = confirmValueChange
)

/**
 * DialogProperties 降級工廠（SDK 36.1 / Compose `2026.06.01` 尚未提供跨視窗模糊參數，
 * 保留相同函式簽章並回傳標準 `DialogProperties`，讓所有彈窗呼叫端免改碼即可編譯）。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberExpressiveDialogProperties(
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    usePlatformDefaultWidth: Boolean = false,
    blurBehindRadius: Dp = 12.dp,
    blurredScrimAlpha: Float = 0.28f,
    fallbackScrimAlpha: Float = 0.52f
): DialogProperties = remember(
    dismissOnBackPress,
    dismissOnClickOutside,
    usePlatformDefaultWidth
) {
    DialogProperties(
        dismissOnBackPress = dismissOnBackPress,
        dismissOnClickOutside = dismissOnClickOutside,
        usePlatformDefaultWidth = usePlatformDefaultWidth
    )
}

/**
 * `CapturedAnimatedVisibility` 降級轉接函式（於 SDK 36.1 環境改委派給標準 `AnimatedVisibility`）。
 */
@Composable
internal fun CompatCapturedAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandIn(),
    exit: ExitTransition = shrinkOut() + fadeOut(),
    label: String = "CompatCapturedAnimatedVisibility",
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        label = label
    ) {
        content()
    }
}

/**
 * 主頁籤平級切換過場轉接函式（於 M3 `1.5.0-alpha17` 環境以標準 Fade-Through 參數對等實作）。
 */
internal fun compatFadeThroughTransition(): ContentTransform =
    (fadeIn(
        animationSpec = tween(
            durationMillis = 210,
            delayMillis = 90,
            easing = LinearEasing
        )
    ) + scaleIn(initialScale = 0.92f)) togetherWith
        (fadeOut(
            animationSpec = tween(
                durationMillis = 90,
                easing = LinearEasing
            )
        ) + scaleOut(targetScale = 0.92f))

/**
 * 滑桿轉接函式（相容 Material 3 `1.5.0-alpha17` 的 `Slider(value, onValueChange, ...)` 簽章）。
 */
@Composable
internal fun M3CompatSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps
    )
}
