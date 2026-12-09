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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
@Composable
fun DreamSpriteWhatIfSandbox(
    scenario: WhatIfScenario,
    isStreaming: Boolean,
    onMortgagePrepayChange: (extraAmount: Long, strategy: PrepaymentStrategy) -> Unit,
    onNewInstallmentChange: (totalAmount: Long, periods: Int) -> Unit,
    onConfirmAskAi: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    Surface(
        shape = RoundedCornerShape(18.dp),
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
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("sprite_whatif_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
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
                enabled = !isStreaming,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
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

        Slider(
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

        // 策略切換：縮短期數 vs 降低月付
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isShorten = scenario.strategy == PrepaymentStrategy.SHORTEN_TERM
            ExpressiveBadge(
                text = stringResource(R.string.mortgage_strategy_shorten),
                containerColor = if (isShorten) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = if (isShorten) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onChange(scenario.extraAmount, PrepaymentStrategy.SHORTEN_TERM) },
                modifier = Modifier.testTag("sprite_whatif_strategy_shorten")
            )
            ExpressiveBadge(
                text = stringResource(R.string.mortgage_strategy_reduce),
                containerColor = if (!isShorten) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = if (!isShorten) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onChange(scenario.extraAmount, PrepaymentStrategy.REDUCE_PAYMENT) },
                modifier = Modifier.testTag("sprite_whatif_strategy_reduce")
            )
        }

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

        Slider(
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(3, 6, 12, 24).forEach { periods ->
                val selected = scenario.simulatedPeriods == periods
                ExpressiveBadge(
                    text = stringResource(R.string.sprite_whatif_periods_chip, periods),
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { onChange(scenario.simulatedTotalAmount, periods) },
                    modifier = Modifier.testTag("sprite_whatif_periods_$periods")
                )
            }
        }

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
