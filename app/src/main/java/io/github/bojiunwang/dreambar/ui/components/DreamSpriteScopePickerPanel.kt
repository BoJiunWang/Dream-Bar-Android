package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteScopePreset
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.time.YearMonth

/**
 * 檔案層級：UI / 圓夢小精靈分析範圍選擇子面板（單一 Sheet 內切換，避免三層 Modal 疊加）
 * 套用模式：Stateless Hoisted Content + In-Sheet Sub-Panel Pattern
 *
 * 為什麼這樣設計（Why）：
 * 在 `ExpressiveAdaptiveFormSheet` 內透過 `AnimatedContent` 切換對話視圖與本面板，
 * 可避免 `Sheet -> Sheet -> Dialog` 的三層疊加體驗；使用者選擇起迄月份（最長 12 個月、不可選未來月）
 * 與單一正規化銀行後，點擊「套用並開啟新分析」即可一步建立新討論串。
 */
@Composable
internal fun DreamSpriteScopePickerPanel(
    initialScope: SpriteAnalysisScope,
    referenceYearMonth: YearMonth,
    minYearMonth: YearMonth,
    availableBanks: List<String>,
    onDirtyChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onApplyScope: (SpriteAnalysisScope) -> Unit,
    modifier: Modifier = Modifier
) {
    DreamSpriteScopePickerContent(
        initialScope = initialScope,
        referenceYearMonth = referenceYearMonth,
        minYearMonth = minYearMonth,
        availableBanks = availableBanks,
        onDirtyChange = onDirtyChange,
        onBack = onBack,
        onApplyScope = onApplyScope,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DreamSpriteScopePickerContent(
    initialScope: SpriteAnalysisScope,
    referenceYearMonth: YearMonth,
    minYearMonth: YearMonth,
    availableBanks: List<String>,
    onDirtyChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onApplyScope: (SpriteAnalysisScope) -> Unit,
    modifier: Modifier = Modifier
) {
    var draftStart by remember(initialScope) { mutableStateOf(initialScope.startYearMonth) }
    var draftEnd by remember(initialScope) { mutableStateOf(initialScope.endYearMonth) }
    var draftBank by remember(initialScope) { mutableStateOf(initialScope.canonicalBankName) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val draftScope = remember(draftStart, draftEnd, draftBank, referenceYearMonth) {
        SpriteAnalysisScope.create(
            startYearMonth = draftStart,
            endYearMonth = draftEnd,
            canonicalBankName = draftBank,
            referenceYearMonth = referenceYearMonth
        )
    }

    LaunchedEffect(draftScope, initialScope) {
        onDirtyChange(draftScope != initialScope)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("sprite_scope_picker_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 頂部標題與返回按鈕
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveIconButton(
                onClick = onBack,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_cancel),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("sprite_scope_back_btn")
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sprite_scope_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.sprite_scope_picker_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 常用快捷區間
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.sprite_scope_preset_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        SpriteScopePreset.THIS_MONTH to R.string.sprite_scope_preset_this_month,
                        SpriteScopePreset.LAST_MONTH to R.string.sprite_scope_preset_last_month,
                        SpriteScopePreset.LAST_3_MONTHS to R.string.sprite_scope_preset_last_3_months,
                        SpriteScopePreset.LAST_6_MONTHS to R.string.sprite_scope_preset_last_6_months,
                        SpriteScopePreset.THIS_YEAR to R.string.sprite_scope_preset_this_year
                    )
                    presets.forEach { (preset, labelRes) ->
                        val resolved = SpriteScopeAggregationEngine.resolvePresetScope(
                            preset = preset,
                            canonicalBankName = draftBank,
                            referenceYearMonth = referenceYearMonth
                        )
                        val selected = draftStart == resolved.startYearMonth && draftEnd == resolved.endYearMonth
                        ExpressiveSelectChip(
                            label = stringResource(labelRes),
                            selected = selected,
                            onClick = {
                                draftStart = resolved.startYearMonth
                                draftEnd = resolved.endYearMonth
                            },
                            modifier = Modifier.testTag("sprite_scope_preset_${preset.name.lowercase()}")
                        )
                    }
                }
            }

            // 2. 起迄月份滾輪欄位
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.sprite_scope_custom_range_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    YearMonthSelectorField(
                        label = stringResource(R.string.sprite_scope_start_month_label),
                        value = draftStart,
                        onClick = { showStartPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sprite_scope_start_field")
                    )
                    YearMonthSelectorField(
                        label = stringResource(R.string.sprite_scope_end_month_label),
                        value = draftEnd,
                        onClick = { showEndPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sprite_scope_end_field")
                    )
                }
            }

            // 3. 單選銀行清單（含「全部（含現金）」）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.sprite_scope_bank_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveSelectChip(
                        label = stringResource(R.string.sprite_scope_bank_all),
                        selected = draftBank == null,
                        onClick = { draftBank = null },
                        modifier = Modifier.testTag("sprite_scope_bank_all")
                    )
                    availableBanks.forEach { bank ->
                        ExpressiveSelectChip(
                            label = bank,
                            selected = draftBank == bank,
                            onClick = { draftBank = bank },
                            modifier = Modifier.testTag("sprite_scope_bank_$bank")
                        )
                    }
                }
            }

            // 4. 計算口徑說明卡
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sprite_scope_manifest_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.sprite_scope_manifest_included),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.sprite_scope_manifest_excluded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ExpressiveFormFooter(
            cancelText = stringResource(R.string.action_cancel),
            confirmText = stringResource(R.string.sprite_scope_apply_btn),
            onCancel = onBack,
            onConfirm = { onApplyScope(draftScope) },
            cancelTestTag = "sprite_scope_cancel_btn",
            confirmTestTag = "sprite_scope_apply_btn"
        )
    }

    if (showStartPicker) {
        ExpressiveYearMonthScrollPickerDialog(
            initialYearMonth = draftStart,
            minYearMonth = minYearMonth,
            maxYearMonth = referenceYearMonth,
            title = stringResource(R.string.sprite_scope_start_month_label),
            onDismiss = { showStartPicker = false },
            onConfirm = { picked ->
                draftStart = picked
                // 自動夾限結束月份，確保 start <= end 且跨度 <= 12 個月
                if (draftEnd.isBefore(picked)) {
                    draftEnd = picked
                }
                val maxEnd = picked.plusMonths((SpriteAnalysisScope.MAX_RANGE_MONTHS - 1).toLong())
                    .let { if (it.isAfter(referenceYearMonth)) referenceYearMonth else it }
                if (draftEnd.isAfter(maxEnd)) {
                    draftEnd = maxEnd
                }
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        ExpressiveYearMonthScrollPickerDialog(
            initialYearMonth = draftEnd,
            minYearMonth = minYearMonth,
            maxYearMonth = referenceYearMonth,
            title = stringResource(R.string.sprite_scope_end_month_label),
            onDismiss = { showEndPicker = false },
            onConfirm = { picked ->
                draftEnd = picked
                // 自動夾限起始月份，確保 start <= end 且跨度 <= 12 個月
                if (draftStart.isAfter(picked)) {
                    draftStart = picked
                }
                val minStart = picked.minusMonths((SpriteAnalysisScope.MAX_RANGE_MONTHS - 1).toLong())
                    .let { if (it.isBefore(minYearMonth)) minYearMonth else it }
                if (draftStart.isBefore(minStart)) {
                    draftStart = minStart
                }
                showEndPicker = false
            }
        )
    }
}

@Composable
private fun YearMonthSelectorField(
    label: String,
    value: YearMonth,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        ExpressiveTextField(
            value = value.toString(),
            onValueChange = {},
            label = label,
            readOnly = true,
            textStyle = MaterialTheme.typography.bodyLarge.tabular(),
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(OutlinedTextFieldDefaults.shape)
                .clearAndSetSemantics {}
                .clickable(role = Role.Button, onClick = onClick)
        )
    }
}

@Preview(name = "Sprite Scope Picker ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 640)
@Composable
internal fun DreamSpriteScopePickerContentZhPreview() {
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteScopePickerContent(
                initialScope = SpriteAnalysisScope.defaultCurrentMonth(YearMonth.of(2026, 12)),
                referenceYearMonth = YearMonth.of(2026, 12),
                minYearMonth = YearMonth.of(2025, 1),
                availableBanks = listOf("玉山銀行", "中國信託", "國泰世華", "台新銀行"),
                onDirtyChange = {},
                onBack = {},
                onApplyScope = {}
            )
        }
    }
}

@Preview(name = "Sprite Scope Picker EN", locale = "en", showBackground = true, widthDp = 412, heightDp = 640)
@Composable
internal fun DreamSpriteScopePickerContentEnPreview() {
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteScopePickerContent(
                initialScope = SpriteAnalysisScope.defaultCurrentMonth(YearMonth.of(2026, 12)),
                referenceYearMonth = YearMonth.of(2026, 12),
                minYearMonth = YearMonth.of(2025, 1),
                availableBanks = listOf("E.SUN", "CTBC", "Cathay"),
                onDirtyChange = {},
                onBack = {},
                onApplyScope = {}
            )
        }
    }
}

@Preview(name = "Sprite Scope Picker 360dp", locale = "zh-rTW", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
internal fun DreamSpriteScopePickerContentNarrowPreview() {
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DreamSpriteScopePickerContent(
                initialScope = SpriteAnalysisScope(YearMonth.of(2026, 10), YearMonth.of(2026, 12), "玉山銀行"),
                referenceYearMonth = YearMonth.of(2026, 12),
                minYearMonth = YearMonth.of(2025, 1),
                availableBanks = listOf("玉山銀行", "中國信託", "國泰世華"),
                onDirtyChange = {},
                onBack = {},
                onApplyScope = {}
            )
        }
    }
}
