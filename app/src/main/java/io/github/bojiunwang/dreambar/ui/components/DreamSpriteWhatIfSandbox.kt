package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.viewmodel.SpriteWhatIfMode
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 檔案層級：UI / 原生 Slider What-If 即時本地試算沙盒（DreamSpriteWhatIfSandbox）
 * 套用模式：Stateless Interactive Simulator + Zero-Hallucination Local Preview
 *
 * 為什麼這樣設計（Why）：
 * 使用者拖拉房貸提前還本金額或模擬新增分期滑桿時，所有數字 100% 由 Kotlin 本地引擎即時重算，
 * 零延遲、零 Token 消耗；確認新情境後才可一鍵請小精靈給出針對性解讀與風險提醒。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DreamSpriteWhatIfSandbox(
    scenario: WhatIfScenario,
    isStreaming: Boolean,
    onMortgagePrepayChange: (extraAmount: Long, strategy: PrepaymentStrategy) -> Unit,
    onNewInstallmentChange: (totalAmount: Long, periods: Int) -> Unit,
    onConfirmAskAi: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    availableModes: List<SpriteWhatIfMode> = emptyList(),
    selectedMode: SpriteWhatIfMode = SpriteWhatIfMode.NONE,
    onSelectMode: (SpriteWhatIfMode) -> Unit = {},
    canAskAi: Boolean = !isStreaming
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sprite_whatif_sandbox")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 標題列
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when (scenario) {
                            is WhatIfScenario.MortgageExtraPrepayment ->
                                stringResource(R.string.sprite_whatif_prepay_title, scenario.loanName)
                            is WhatIfScenario.InstallmentPayoffPreview ->
                                stringResource(R.string.sprite_whatif_payoff_title, scenario.itemName)
                            is WhatIfScenario.NewInstallmentStressTest ->
                                stringResource(R.string.sprite_whatif_new_item_title)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ExpressiveIconButton(
                    onClick = onClose,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("sprite_whatif_close_btn")
                )
            }

            if (availableModes.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableModes.forEach { mode ->
                        val labelRes = when (mode) {
                            SpriteWhatIfMode.MORTGAGE_PREPAY -> R.string.sprite_whatif_mode_mortgage
                            SpriteWhatIfMode.INSTALLMENT_PAYOFF -> R.string.sprite_whatif_mode_payoff
                            SpriteWhatIfMode.NEW_INSTALLMENT -> R.string.sprite_whatif_mode_new_item
                            SpriteWhatIfMode.NONE -> return@forEach
                        }
                        ExpressiveSelectChip(
                            label = stringResource(labelRes),
                            selected = mode == selectedMode,
                            onClick = { onSelectMode(mode) },
                            modifier = Modifier.testTag("sprite_whatif_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            when (scenario) {
                is WhatIfScenario.MortgageExtraPrepayment -> {
                    MortgagePrepaySandboxContent(
                        scenario = scenario,
                        numFmt = numFmt,
                        onChange = onMortgagePrepayChange
                    )
                }

                is WhatIfScenario.InstallmentPayoffPreview -> {
                    InstallmentPayoffSandboxContent(
                        scenario = scenario,
                        numFmt = numFmt
                    )
                }

                is WhatIfScenario.NewInstallmentStressTest -> {
                    NewInstallmentSandboxContent(
                        scenario = scenario,
                        numFmt = numFmt,
                        onChange = onNewInstallmentChange
                    )
                }
            }

            ExpressiveButton(
                onClick = onConfirmAskAi,
                enabled = canAskAi && !isStreaming,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sprite_whatif_confirm_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.sprite_whatif_ask_ai_btn))
            }
        }
    }
}

@Composable
private fun MortgagePrepaySandboxContent(
    scenario: WhatIfScenario.MortgageExtraPrepayment,
    numFmt: NumberFormat,
    onChange: (Long, PrepaymentStrategy) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.sprite_whatif_extra_amount_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "NT$${numFmt.format(scenario.extraAmount)}",
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        M3CompatSlider(
            value = scenario.extraAmount.coerceIn(50_000L, 2_000_000L).toFloat(),
            onValueChange = { raw ->
                val stepped = ((raw / 50_000f).roundToLong() * 50_000L).coerceIn(50_000L, 2_000_000L)
                onChange(stepped, scenario.strategy)
            },
            valueRange = 50_000f..2_000_000f,
            steps = 38,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sprite_whatif_prepay_slider")
        )

        // 策略切換：原生 M3 Expressive ToggleButton Group（縮短期數 vs 降低月付）
        ExpressiveConnectedButtonGroup(
            items = listOf(PrepaymentStrategy.SHORTEN_TERM, PrepaymentStrategy.REDUCE_PAYMENT),
            selectedItem = scenario.strategy,
            onItemSelected = { strategy -> onChange(scenario.extraAmount, strategy) },
            labelProvider = { strategy ->
                stringResource(
                    if (strategy == PrepaymentStrategy.SHORTEN_TERM) {
                        R.string.mortgage_strategy_shorten
                    } else {
                        R.string.mortgage_strategy_reduce
                    }
                ).replace("・", "\n")
            },
            tagProvider = { strategy ->
                if (strategy == PrepaymentStrategy.SHORTEN_TERM) {
                    "sprite_whatif_strategy_shorten"
                } else {
                    "sprite_whatif_strategy_reduce"
                }
            },
            onElevatedSurface = true
        )

        // 即時本地精算指標卡
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SandboxMetricTile(
                label = stringResource(R.string.sprite_whatif_interest_saved),
                value = "NT$${numFmt.format(scenario.interestSavedDelta)}",
                highlight = true,
                modifier = Modifier.weight(1f)
            )
            SandboxMetricTile(
                label = if (scenario.strategy == PrepaymentStrategy.SHORTEN_TERM) {
                    stringResource(R.string.sprite_whatif_months_saved)
                } else {
                    stringResource(R.string.sprite_whatif_new_monthly)
                },
                value = if (scenario.strategy == PrepaymentStrategy.SHORTEN_TERM) {
                    formatSavedMonthsText(scenario.monthsSavedDelta)
                } else {
                    "NT$${numFmt.format(scenario.afterMonthlyPayment)}"
                },
                highlight = false,
                modifier = Modifier.weight(1f)
            )
        }

        // 若處於綁約期且需違約金，明確顯示違約金與淨省息效益
        if (scenario.isInLockIn) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.semanticColors.almostDoneContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.semanticColors.onAlmostDoneContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.sprite_whatif_lockin_warning,
                            "NT$${numFmt.format(scenario.estimatedPenalty)}",
                            "NT$${numFmt.format(scenario.netBenefit)}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.semanticColors.onAlmostDoneContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun InstallmentPayoffSandboxContent(
    scenario: WhatIfScenario.InstallmentPayoffPreview,
    numFmt: NumberFormat
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SandboxMetricTile(
                label = stringResource(R.string.sprite_whatif_freed_monthly),
                value = "+NT$${numFmt.format(scenario.freedMonthlyAmount)}",
                highlight = true,
                modifier = Modifier.weight(1f)
            )
            SandboxMetricTile(
                label = stringResource(R.string.sprite_whatif_payoff_cost),
                value = "NT$${numFmt.format(scenario.remainingAmount)}",
                highlight = false,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = stringResource(
                R.string.sprite_whatif_outflow_compare,
                "NT$${numFmt.format(scenario.beforeTotalMonthlyOutflow)}",
                "NT$${numFmt.format(scenario.afterTotalMonthlyOutflow)}"
            ),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (scenario.beforeBurdenRatioPercent != null && scenario.afterBurdenRatioPercent != null) {
            Text(
                text = stringResource(
                    R.string.sprite_whatif_burden_compare,
                    String.format(Locale.US, "%.1f%%", scenario.beforeBurdenRatioPercent),
                    String.format(Locale.US, "%.1f%%", scenario.afterBurdenRatioPercent)
                ),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.semanticColors.paidOff
            )
        }
    }
}

@Composable
private fun NewInstallmentSandboxContent(
    scenario: WhatIfScenario.NewInstallmentStressTest,
    numFmt: NumberFormat,
    onChange: (Long, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.sprite_whatif_new_amount_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "NT$${numFmt.format(scenario.simulatedTotalAmount)}",
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        M3CompatSlider(
            value = scenario.simulatedTotalAmount.coerceIn(6_000L, 180_000L).toFloat(),
            onValueChange = { raw ->
                val stepped = ((raw / 6_000f).roundToLong() * 6_000L).coerceIn(6_000L, 180_000L)
                onChange(stepped, scenario.simulatedPeriods)
            },
            valueRange = 6_000f..180_000f,
            steps = 28,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sprite_whatif_new_item_slider")
        )

        ExpressiveConnectedButtonGroup(
            items = listOf(3, 6, 12, 24),
            selectedItem = scenario.simulatedPeriods,
            onItemSelected = { periods -> onChange(scenario.simulatedTotalAmount, periods) },
            labelProvider = { periods -> stringResource(R.string.sprite_whatif_periods_chip, periods) },
            tagProvider = { periods -> "sprite_whatif_periods_$periods" },
            onElevatedSurface = true
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SandboxMetricTile(
                label = stringResource(R.string.sprite_whatif_monthly_delta),
                value = "+NT$${numFmt.format(scenario.monthlyDelta)}",
                highlight = false,
                modifier = Modifier.weight(1f)
            )
            SandboxMetricTile(
                label = stringResource(R.string.sprite_whatif_new_total_outflow),
                value = "NT$${numFmt.format(scenario.afterCombinedMonthlyOutflow)}",
                highlight = (scenario.afterBurdenRatioPercent ?: 0.0) >= 50.0,
                modifier = Modifier.weight(1f)
            )
        }
        if (scenario.beforeBurdenRatioPercent != null && scenario.afterBurdenRatioPercent != null) {
            Text(
                text = stringResource(
                    R.string.sprite_whatif_burden_compare,
                    String.format(Locale.US, "%.1f%%", scenario.beforeBurdenRatioPercent),
                    String.format(Locale.US, "%.1f%%", scenario.afterBurdenRatioPercent)
                ),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = if (scenario.afterBurdenRatioPercent >= 50.0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun SandboxMetricTile(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) {
            MaterialTheme.semanticColors.paidOffContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) {
                    MaterialTheme.semanticColors.onPaidOffContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (highlight) {
                    MaterialTheme.semanticColors.onPaidOffContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
