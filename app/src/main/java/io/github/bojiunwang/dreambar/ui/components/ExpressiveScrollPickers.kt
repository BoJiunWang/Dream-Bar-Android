package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollField
import androidx.compose.material3.ScrollFieldColors
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.ScrollFieldState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.Locale

/**
 * 檔案層級：UI / 共用 Material Design 3 Expressive 滾輪選擇元件層
 * 套用模式：Facade Pattern + Composite Pattern（集中封裝 M3 1.6.0-alpha03 `ScrollField` 與對話框外殼）
 * 原生 API：`ScrollField`、`rememberScrollFieldState`、`ScrollFieldDefaults.overshootSelectionAnimationSpec`、
 *           `ScrollFieldDefaults.flingBehavior`、`LocalHapticFeedback`
 *
 * 為什麼這樣設計（Why）：
 * 1. 全 App 有多個「每日提醒時間（HH:mm）」與「每月 1–31 日（結帳日／繳款日／房貸與公益扣款日）」選取情境；
 *    過去各表單分散使用數字鍵盤輸入文字並各自維護 `isError` 驗證與字串轉型，操作繁瑣且易誤填越界值。
 * 2. 集中封裝為共用 M3 Expressive `ScrollField` 滾輪後，不僅保證輸出值恆合法（00–23 / 00–59 / 1–31），
 *    也統一套用 `overshootSelectionAnimationSpec` 物理微彈簧、慣性吸附 `flingBehavior` 與觸覺微震回饋，
 *    避免各畫面重複實作樣式分歧的選擇器。
 */

private val TIME_QUICK_PRESETS: List<Pair<Int, Int>> = listOf(
    8 to 0,
    9 to 0,
    12 to 30,
    20 to 0,
    21 to 0
)

private val DAY_OF_MONTH_QUICK_PRESETS: List<Int> = listOf(1, 5, 10, 15, 20, 25, 28)

/**
 * 單一欄位的 M3 Expressive 垂直吸附滾輪，統一封裝彈性 overshoot 動效、fling 吸附與觸覺刻度回饋。
 *
 * 關鍵知識點：
 * `material3 1.6.0-alpha03` 的 `ScrollField` 本身無內建震動，因此透過 `LaunchedEffect(state.selectedOption)`
 * 搭配 `LocalHapticFeedback` 在選項「實際切換」時送出輕微 `TextHandleMove` 觸覺回饋（跳過首次掛載）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveScrollWheel(
    state: ScrollFieldState,
    contentDescription: String,
    labelFormatter: (Int) -> String,
    accessibilityFormatter: (Int) -> String,
    modifier: Modifier = Modifier,
    width: Dp = 96.dp,
    height: Dp = 156.dp, // 3 × 官方 ItemHeight (52dp)，讓上下相鄰數字保留舒適留白不貼邊
    enabled: Boolean = true,
    colors: ScrollFieldColors = ScrollFieldDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContentColor = MaterialTheme.colorScheme.primary
    )
) {
    val haptic = LocalHapticFeedback.current
    var lastSelected by remember(state) { mutableStateOf(state.selectedOption) }
    val selectionSpec = ScrollFieldDefaults.overshootSelectionAnimationSpec
    val flingBehavior = ScrollFieldDefaults.flingBehavior(state)

    // 每次滾輪停留索引改變時觸發輕微機械刻度震動，提升滑動辨識感
    LaunchedEffect(state.selectedOption) {
        if (state.selectedOption != lastSelected) {
            lastSelected = state.selectedOption
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    ScrollField(
        state = state,
        contentDescription = contentDescription,
        modifier = modifier.size(width = width, height = height),
        enabled = enabled,
        colors = colors,
        fieldAccessibilityDescription = accessibilityFormatter,
        selectionAnimationSpec = selectionSpec,
        flingBehavior = flingBehavior,
        field = { index, selected, isFieldEnabled ->
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.0f else 0.84f,
                animationSpec = selectionSpec,
                label = "scroll_field_item_scale"
            )
            val alpha by animateFloatAsState(
                targetValue = if (selected) 1.0f else 0.56f,
                animationSpec = selectionSpec,
                label = "scroll_field_item_alpha"
            )
            Box(
                modifier = Modifier.fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFormatter(index),
                    style = if (selected) {
                        MaterialTheme.typography.displaySmallEmphasized.tabular()
                    } else {
                        MaterialTheme.typography.headlineSmall.tabular()
                    },
                    color = when {
                        isFieldEnabled && selected -> colors.selectedContentColor
                        isFieldEnabled -> colors.contentColor
                        selected -> colors.disabledSelectedContentColor
                        else -> colors.disabledContentColor
                    },
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
                )
            }
        }
    )
}

/**
 * 24 小時制雙輪時間選擇對話框（小時 00–23 × 分鐘 00–59），內建即時預覽膠囊與常用時段快選晶片。
 *
 * 為什麼拆出 [ExpressiveTimeScrollPickerContent]：
 * `android preview render`（layoutlib）不會合成 `Dialog(...)` 的獨立 Window，
 * 抽離無外框的 stateless Content 後，即可免開模擬器直接渲染雙語預覽 PNG。
 */
@Composable
fun ExpressiveTimeScrollPickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    title: String = stringResource(R.string.reminder_time_picker_title),
    subtitle: String = stringResource(R.string.reminder_time_picker_subtitle)
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveTimeScrollPickerContent(
            initialHour = initialHour,
            initialMinute = initialMinute,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            title = title,
            subtitle = subtitle
        )
    }
}

/**
 * [ExpressiveTimeScrollPickerDialog] 之無外層 Window 內容元件，供正式對話框與 `@Preview` 截圖共用。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTimeScrollPickerContent(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    title: String = stringResource(R.string.reminder_time_picker_title),
    subtitle: String = stringResource(R.string.reminder_time_picker_subtitle),
    modifier: Modifier = Modifier
) {
    val safeHour = initialHour.coerceIn(0, 23)
    val safeMinute = initialMinute.coerceIn(0, 59)
    val hourState = rememberScrollFieldState(itemCount = 24, index = safeHour)
    val minuteState = rememberScrollFieldState(itemCount = 60, index = safeMinute)
    val scope = rememberCoroutineScope()

    val previewText = remember(hourState.selectedOption, minuteState.selectedOption) {
        String.format(Locale.US, "%02d:%02d", hourState.selectedOption, minuteState.selectedOption)
    }

    val hourCd = stringResource(R.string.scroll_picker_hour_cd)
    val minuteCd = stringResource(R.string.scroll_picker_minute_cd)
    val hourItemFmt = stringResource(R.string.scroll_picker_hour_item_cd)
    val minuteItemFmt = stringResource(R.string.scroll_picker_minute_item_cd)

    ExpressiveDialogSurface(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(max = 420.dp)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("time_picker_preview_text")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 雙欄 M3 Expressive ScrollField 滾輪面板
            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.scroll_picker_hour_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ExpressiveScrollWheel(
                            state = hourState,
                            contentDescription = hourCd,
                            labelFormatter = { index -> String.format(Locale.US, "%02d", index) },
                            accessibilityFormatter = { index -> String.format(hourItemFmt, index) },
                            width = 104.dp,
                            modifier = Modifier.testTag("time_picker_hour_wheel")
                        )
                    }

                    Text(
                        text = ":",
                        style = MaterialTheme.typography.displaySmallEmphasized.tabular(),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 20.dp, start = 12.dp, end = 12.dp)
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.scroll_picker_minute_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ExpressiveScrollWheel(
                            state = minuteState,
                            contentDescription = minuteCd,
                            labelFormatter = { index -> String.format(Locale.US, "%02d", index) },
                            accessibilityFormatter = { index -> String.format(minuteItemFmt, index) },
                            width = 104.dp,
                            modifier = Modifier.testTag("time_picker_minute_wheel")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.scroll_picker_presets_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            ExpressiveSelectChipRow(
                items = TIME_QUICK_PRESETS,
                isSelected = { (h, m) ->
                    hourState.selectedOption == h && minuteState.selectedOption == m
                },
                labelProvider = { (h, m) -> String.format(Locale.US, "%02d:%02d", h, m) },
                onItemClick = { (h, m) ->
                    scope.launch {
                        launch { hourState.animateScrollToOption(h) }
                        launch { minuteState.animateScrollToOption(m) }
                    }
                },
                tagProvider = { (h, m) -> "time_preset_${h}_${m}" }
            )

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    modifier = Modifier.testTag("time_picker_cancel_btn")
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = { onConfirm(hourState.selectedOption, minuteState.selectedOption) },
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier.testTag("time_picker_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

/**
 * 每月固定日期（1–31 日）滾輪選擇對話框，供銀行結帳日／繳款日、房貸繳款日與愛心扣款日共用。
 * 內層抽離為 [ExpressiveDayOfMonthScrollPickerContent] 以支援免模擬器 `android preview render`。
 */
@Composable
fun ExpressiveDayOfMonthScrollPickerDialog(
    initialDay: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (day: Int) -> Unit,
    subtitle: String = stringResource(R.string.day_of_month_picker_subtitle)
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDayOfMonthScrollPickerContent(
            initialDay = initialDay,
            title = title,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            subtitle = subtitle
        )
    }
}

/**
 * [ExpressiveDayOfMonthScrollPickerDialog] 之無外層 Window 內容元件，供正式對話框與 `@Preview` 截圖共用。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveDayOfMonthScrollPickerContent(
    initialDay: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (day: Int) -> Unit,
    subtitle: String = stringResource(R.string.day_of_month_picker_subtitle),
    modifier: Modifier = Modifier
) {
    val safeDay = initialDay.coerceIn(1, 31)
    val dayState = rememberScrollFieldState(itemCount = 31, index = safeDay - 1)
    val scope = rememberCoroutineScope()

    val selectedDay = (dayState.selectedOption + 1).coerceIn(1, 31)
    val wheelCd = stringResource(R.string.day_of_month_wheel_cd)
    val dayItemFmt = stringResource(R.string.day_of_month_item_cd)
    val presetChipFmt = stringResource(R.string.day_of_month_preset_chip)

    ExpressiveDialogSurface(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(max = 400.dp)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.day_of_month_display, selectedDay),
                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("day_picker_preview_text")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    ExpressiveScrollWheel(
                        state = dayState,
                        contentDescription = wheelCd,
                        labelFormatter = { index -> String.format(Locale.US, "%02d", index + 1) },
                        accessibilityFormatter = { index -> String.format(dayItemFmt, index + 1) },
                        width = 128.dp,
                        modifier = Modifier.testTag("day_picker_wheel")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.scroll_picker_presets_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            ExpressiveSelectChipRow(
                items = DAY_OF_MONTH_QUICK_PRESETS,
                isSelected = { day -> selectedDay == day },
                labelProvider = { day -> String.format(presetChipFmt, day) },
                onItemClick = { day ->
                    scope.launch { dayState.animateScrollToOption(day - 1) }
                },
                tagProvider = { day -> "day_preset_$day" }
            )

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    modifier = Modifier.testTag("day_picker_cancel_btn")
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = { onConfirm(selectedDay) },
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier.testTag("day_picker_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

/**
 * 可點擊的「每月 1–31 日」表單欄位：外型沿用 [ExpressiveTextField]，點擊開啟 [ExpressiveDayOfMonthScrollPickerDialog]。
 *
 * 當 [locked] 為 `true`（例如愛心公益信用卡捐款自動同步銀行繳款日時）停用點擊並顯示鎖定圖示。
 * 外層 `Box` 使用 `semantics(mergeDescendants = true)`，確保自動化測試同時能對 [fieldTestTag] 執行
 * `assertTextContains("25")` 與 `performClick()`，TalkBack 也能一次唸出完整標籤與日期。
 */
@Composable
fun ExpressiveDayOfMonthField(
    day: Int,
    onDaySelected: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    dialogTitle: String = label,
    dialogSubtitle: String = stringResource(R.string.day_of_month_picker_subtitle),
    fieldTestTag: String? = null,
    locked: Boolean = false,
    trailingIcon: ImageVector = if (locked) Icons.Default.Link else Icons.Default.CalendarMonth
) {
    val safeDay = day.coerceIn(1, 31)
    var showDialog by remember { mutableStateOf(false) }
    val displayText = stringResource(R.string.day_of_month_display, safeDay)

    val outerSemantics = Modifier
        .then(if (fieldTestTag != null) Modifier.testTag(fieldTestTag) else Modifier)
        .semantics(mergeDescendants = true) {
            text = AnnotatedString(displayText)
            if (!locked) {
                role = Role.Button
                contentDescription = "$label, $displayText"
            }
        }
        .then(
            if (!locked) {
                Modifier.clickable(role = Role.Button) { showDialog = true }
            } else {
                Modifier
            }
        )

    Box(modifier = modifier.then(outerSemantics)) {
        ExpressiveTextField(
            value = displayText,
            onValueChange = {},
            label = label,
            readOnly = true,
            textStyle = MaterialTheme.typography.bodyLarge.tabular(),
            trailingIcon = {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (!locked) {
            // 透明覆蓋層攔截整欄點擊，確保點選日期文字或圖示皆開啟 M3 Expressive ScrollField 滾輪；
            // clearAndSetSemantics 避免在 mergeDescendants 外殼內產生重複的點擊語意子節點
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(OutlinedTextFieldDefaults.shape)
                    .clearAndSetSemantics {}
                    .clickable(
                        role = Role.Button,
                        onClick = { showDialog = true }
                    )
            )
        }
    }

    if (showDialog && !locked) {
        ExpressiveDayOfMonthScrollPickerDialog(
            initialDay = safeDay,
            title = dialogTitle,
            subtitle = dialogSubtitle,
            onDismiss = { showDialog = false },
            onConfirm = { picked ->
                onDaySelected(picked)
                showDialog = false
            }
        )
    }
}

/**
 * 年月雙輪選擇對話框（跨模組共用 M3 Expressive `ScrollField`），支援 `minYearMonth`／`maxYearMonth` 動態夾限。
 *
 * 為什麼拆出 [ExpressiveYearMonthScrollPickerContent]（Why）：
 * `layoutlib` 靜態預覽無法合成 `Dialog` 獨立 Window；抽離無外框內容後可同時支援正式彈窗與雙語 `@Preview`。
 */
@Composable
fun ExpressiveYearMonthScrollPickerDialog(
    initialYearMonth: YearMonth,
    minYearMonth: YearMonth,
    maxYearMonth: YearMonth,
    onDismiss: () -> Unit,
    onConfirm: (YearMonth) -> Unit,
    title: String = stringResource(R.string.year_month_picker_title),
    subtitle: String = stringResource(R.string.year_month_picker_subtitle)
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveYearMonthScrollPickerContent(
            initialYearMonth = initialYearMonth,
            minYearMonth = minYearMonth,
            maxYearMonth = maxYearMonth,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            title = title,
            subtitle = subtitle
        )
    }
}

/**
 * [ExpressiveYearMonthScrollPickerDialog] 之無外層 Window 內容元件，供正式對話框與 `@Preview` 共用。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveYearMonthScrollPickerContent(
    initialYearMonth: YearMonth,
    minYearMonth: YearMonth,
    maxYearMonth: YearMonth,
    onDismiss: () -> Unit,
    onConfirm: (YearMonth) -> Unit,
    title: String = stringResource(R.string.year_month_picker_title),
    subtitle: String = stringResource(R.string.year_month_picker_subtitle),
    modifier: Modifier = Modifier
) {
    val safeMax = if (maxYearMonth.isBefore(minYearMonth)) minYearMonth else maxYearMonth
    val safeInitial = when {
        initialYearMonth.isBefore(minYearMonth) -> minYearMonth
        initialYearMonth.isAfter(safeMax) -> safeMax
        else -> initialYearMonth
    }
    val years = remember(minYearMonth.year, safeMax.year) {
        (minYearMonth.year..safeMax.year).toList()
    }
    val initialYearIndex = remember(years, safeInitial.year) {
        years.indexOf(safeInitial.year).coerceAtLeast(0)
    }
    val yearState = rememberScrollFieldState(itemCount = years.size, index = initialYearIndex)
    val selectedYear = years.getOrElse(yearState.selectedOption) { safeInitial.year }
    val minMonth = if (selectedYear == minYearMonth.year) minYearMonth.monthValue else 1
    val maxMonth = if (selectedYear == safeMax.year) safeMax.monthValue else 12
    val months = remember(minMonth, maxMonth) { (minMonth..maxMonth).toList() }

    var rememberedMonth by remember(safeInitial) { mutableStateOf(safeInitial.monthValue) }
    val clampedMonth = rememberedMonth.coerceIn(minMonth, maxMonth)
    val selectedYearMonth = YearMonth.of(selectedYear, clampedMonth)

    val yearCd = stringResource(R.string.year_month_picker_year_cd)
    val monthCd = stringResource(R.string.year_month_picker_month_cd)
    val yearItemFmt = stringResource(R.string.year_month_picker_year_item_cd)
    val monthItemFmt = stringResource(R.string.year_month_picker_month_item_cd)

    ExpressiveDialogSurface(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(max = 420.dp)
            .testTag("year_month_picker_dialog")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("year_month_picker_preview")
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedYearMonth.toString(),
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveScrollWheel(
                    state = yearState,
                    contentDescription = yearCd,
                    labelFormatter = { idx -> years.getOrElse(idx) { selectedYear }.toString() },
                    accessibilityFormatter = { idx -> String.format(yearItemFmt, years.getOrElse(idx) { selectedYear }) },
                    width = 112.dp,
                    modifier = Modifier.testTag("year_month_picker_year_wheel")
                )
                Spacer(modifier = Modifier.width(12.dp))
                // 切換年份時重建月份滾輪，立即夾限至合法月份區間（不超出 min/max）
                key(selectedYear, minMonth, maxMonth) {
                    val monthIndex = months.indexOf(clampedMonth).coerceAtLeast(0)
                    val monthState = rememberScrollFieldState(itemCount = months.size, index = monthIndex)
                    LaunchedEffect(monthState.selectedOption) {
                        rememberedMonth = months.getOrElse(monthState.selectedOption) { clampedMonth }
                    }
                    ExpressiveScrollWheel(
                        state = monthState,
                        contentDescription = monthCd,
                        labelFormatter = { idx -> String.format(Locale.US, "%02d", months.getOrElse(idx) { clampedMonth }) },
                        accessibilityFormatter = { idx -> String.format(monthItemFmt, months.getOrElse(idx) { clampedMonth }) },
                        width = 88.dp,
                        modifier = Modifier.testTag("year_month_picker_month_wheel")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    modifier = Modifier.testTag("year_month_picker_cancel_btn")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = { onConfirm(selectedYearMonth) },
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier.testTag("year_month_picker_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Preview(name = "YearMonth Picker ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
internal fun ExpressiveYearMonthScrollPickerContentZhPreview() {
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveYearMonthScrollPickerContent(
                initialYearMonth = YearMonth.of(2026, 10),
                minYearMonth = YearMonth.of(2025, 1),
                maxYearMonth = YearMonth.of(2026, 12),
                onDismiss = {},
                onConfirm = {}
            )
        }
    }
}

@Preview(name = "YearMonth Picker EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
internal fun ExpressiveYearMonthScrollPickerContentEnPreview() {
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveYearMonthScrollPickerContent(
                initialYearMonth = YearMonth.of(2026, 10),
                minYearMonth = YearMonth.of(2025, 1),
                maxYearMonth = YearMonth.of(2026, 12),
                onDismiss = {},
                onConfirm = {}
            )
        }
    }
}

@Preview(name = "YearMonth Picker 360dp", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
internal fun ExpressiveYearMonthScrollPickerContentNarrowPreview() {
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveYearMonthScrollPickerContent(
                initialYearMonth = YearMonth.of(2026, 12),
                minYearMonth = YearMonth.of(2025, 6),
                maxYearMonth = YearMonth.of(2026, 12),
                onDismiss = {},
                onConfirm = {}
            )
        }
    }
}

@Preview(name = "Time Scroll Picker (zh-TW)", locale = "zh-rTW", showBackground = true)
@Composable
private fun ExpressiveTimeScrollPickerDialogPreviewZh() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveTimeScrollPickerContent(
                initialHour = 9,
                initialMinute = 30,
                onDismiss = {},
                onConfirm = { _, _ -> }
            )
        }
    }
}

@Preview(name = "Time Scroll Picker (EN)", locale = "en", showBackground = true)
@Composable
private fun ExpressiveTimeScrollPickerDialogPreviewEn() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveTimeScrollPickerContent(
                initialHour = 20,
                initialMinute = 0,
                onDismiss = {},
                onConfirm = { _, _ -> }
            )
        }
    }
}

@Preview(name = "Day Scroll Picker (zh-TW)", locale = "zh-rTW", showBackground = true)
@Composable
private fun ExpressiveDayOfMonthScrollPickerDialogPreviewZh() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveDayOfMonthScrollPickerContent(
                initialDay = 15,
                title = "扣款日",
                onDismiss = {},
                onConfirm = {}
            )
        }
    }
}

@Preview(name = "Day Scroll Picker (EN)", locale = "en", showBackground = true)
@Composable
private fun ExpressiveDayOfMonthScrollPickerDialogPreviewEn() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            ExpressiveDayOfMonthScrollPickerContent(
                initialDay = 28,
                title = "Due Day",
                onDismiss = {},
                onConfirm = {}
            )
        }
    }
}
