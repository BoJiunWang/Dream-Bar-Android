package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.isCrossWindowBlurEnabled
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/**
 * 檔案層級：UI / Compose 1.13+ 與 Material 3 1.6（SDK 37.2）API 統一適配層
 * 套用模式：Facade / Adapter Pattern（集中封裝 Compose 1.13 與 Material 3 1.6 實驗性 API）
 *
 * 為什麼這樣設計（Why）：
 * 全專案統一採用 Android SDK 37.2 + Compose BOM `2026.12.00` + Material 3 `1.6.0-alpha02`，
 * 集中啟用 Compose 1.13 跨視窗模糊（`blurBehindRadius`）、`CapturedAnimatedVisibility`、
 * M3 1.6 `FadeThroughNavigationTransitions` 以及無棄用警告的 `ListItem(..., content = ...)`、
 * `rememberBottomSheetState` 與 `rememberSliderState`，讓各畫面呼叫端保持簡潔一致的介面。
 */

/**
 * 非互動版 Material 3 `ListItem` 轉接函式（M3 1.5+ trailing `content` 簽章，無棄用警告）。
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

/**
 * ModalBottomSheet 狀態轉接函式（M3 1.5+ 統一版 `rememberBottomSheetState`）。
 */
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

/**
 * Compose 1.13 原生跨視窗模糊 DialogProperties 工廠（含省電／不支援裝置之遮罩降級保護）：
 *
 * 為什麼這樣設計（Why）：
 * - 透過 `LocalWindowInfo.current.isCrossWindowBlurEnabled` 動態偵測系統跨視窗模糊狀態。
 * - 裝置支援且未開啟省電模式時啟用 `blurBehindRadius` 搭配較通透的 `blurredScrimAlpha`；
 * - 若不支援模糊或執行期被系統關閉，則退回 `0.dp` 並提高 `fallbackScrimAlpha`，確保彈窗與背景對比清晰。
 */
@Composable
fun rememberExpressiveDialogProperties(
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    usePlatformDefaultWidth: Boolean = false,
    decorFitsSystemWindows: Boolean = true,
    blurBehindRadius: Dp = 12.dp,
    blurredScrimAlpha: Float = 0.28f,
    fallbackScrimAlpha: Float = 0.52f
): DialogProperties {
    val isBlurEnabled = LocalWindowInfo.current.isCrossWindowBlurEnabled
    return remember(
        dismissOnBackPress,
        dismissOnClickOutside,
        usePlatformDefaultWidth,
        decorFitsSystemWindows,
        blurBehindRadius,
        blurredScrimAlpha,
        fallbackScrimAlpha,
        isBlurEnabled
    ) {
        DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = usePlatformDefaultWidth,
            decorFitsSystemWindows = decorFitsSystemWindows,
            blurBehindRadius = if (isBlurEnabled) blurBehindRadius else 0.dp,
            scrimAlpha = if (isBlurEnabled) blurredScrimAlpha else fallbackScrimAlpha
        )
    }
}

/**
 * Compose 1.13 `CapturedAnimatedVisibility` 轉接函式：
 * 退場時立即釋放子樹組合並以最後一幀快照播放退場動畫，避免退場期間仍回應觸控或浪費重組成本。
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
    CapturedAnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        label = label,
        content = content
    )
}

/**
 * 主頁籤平級切換過場轉接函式（採用 Material 3 1.6 官方 `FadeThroughNavigationTransitions`）。
 */
internal fun compatFadeThroughTransition(): ContentTransform =
    FadeThroughNavigationTransitions.transform()

/**
 * 滑桿轉接函式（採用 Material 3 1.6 官方無棄用警告之 `rememberSliderState` + `Slider(state, onValueChange)` 簽章）。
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
    val sliderState = rememberSliderState(
        value = value,
        steps = steps,
        trackRange = valueRange
    )
    LaunchedEffect(value) {
        if (sliderState.value != value) {
            sliderState.value = value
        }
    }
    Slider(
        state = sliderState,
        onValueChange = { updated ->
            sliderState.value = updated
            onValueChange(updated)
        },
        modifier = modifier,
        enabled = enabled
    )
}
