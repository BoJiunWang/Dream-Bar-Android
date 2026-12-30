package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.CalcOperator
import io.github.bojiunwang.dreambar.domain.engine.QuickCalculatorState
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 快速記帳內建四則計算機鍵盤元件（純無狀態 Composable）
 * 套用模式：Stateless Composite Component + State Hoisting
 * 原生 API：M3 Expressive ButtonDefaults.shapesFor()、LocalHapticFeedback、navigationBarsPadding
 *
 * 為什麼這樣設計（Why）：
 * 1. 採預設收合（Collapsible Dock）＋狀態提升（State Hoisting）：預設僅停駐「可點擊金額輸入條」
 *    與「再記一筆 / 完成儲存」操作列，把上方 70% 以上空間還給分類、帳戶、銀行與日期表單；
 *    點擊金額條才以 M3 Expressive 彈簧動畫展開 4×4 四則鍵盤，編輯或掃發票預填金額時無需展開即可存檔。
 * 2. 嚴格遵循 Dream Bar M3 Expressive 色階：金額條與數字鍵使用 `surfaceContainerLowest` 浮於
 *    `surfaceContainer` 鍵盤底座、四則運算子使用 `secondaryContainer`、主儲存鍵使用 `primary`，
 *    在淺色 Pure Frost White 與深色 Deep Frost Night 皆清晰柔和且支援等寬數字 `.tabular()`。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailyQuickCalculatorKeypad(
    state: QuickCalculatorState,
    accentColor: Color,
    canSave: Boolean,
    showSaveAndContinue: Boolean,
    onDigit: (String) -> Unit,
    onOperator: (CalcOperator) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onSaveAndContinue: () -> Unit,
    onSaveDone: () -> Unit,
    modifier: Modifier = Modifier,
    amountPrefix: String = "NT$",
    expanded: Boolean = false,
    onToggleExpanded: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val amountColor by animateColorAsState(
        targetValue = if (state.divisionByZero) MaterialTheme.colorScheme.error else accentColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "calc_amount_color"
    )
    val toggleCd = stringResource(
        if (expanded) R.string.quick_entry_collapse_keypad_cd else R.string.quick_entry_expand_keypad_cd
    )
    val amountBarShape = MaterialTheme.shapes.large
    val motion = MaterialTheme.motionScheme

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_calc_keypad")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 可點擊金額與即時算式輸入條（收合時提供明確點擊提示與展開箭頭，展開時強化外框焦點）
            Surface(
                shape = amountBarShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    width = if (expanded) 2.dp else 1.5.dp,
                    color = if (expanded) accentColor else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(amountBarShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = toggleCd,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleExpanded()
                        }
                    )
                    .testTag("quick_calc_amount_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Calculate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(
                                    if (state.hasOperator) {
                                        R.string.quick_entry_calc_expr_label
                                    } else {
                                        R.string.quick_entry_amount_label
                                    }
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            if (state.divisionByZero) {
                                Text(
                                    text = stringResource(R.string.quick_entry_calc_div_zero),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1
                                )
                            } else if (state.hasOperator) {
                                Text(
                                    text = state.expression,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("quick_calc_expression")
                                )
                            } else if (!expanded) {
                                Text(
                                    text = stringResource(R.string.quick_entry_amount_tap_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = amountPrefix,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "$amountPrefix${numFmt.format(state.evaluatedAmount)}",
                            style = MaterialTheme.typography.headlineSmallEmphasized.tabular(),
                            color = amountColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("quick_calc_amount")
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Default.KeyboardArrowDown
                                } else {
                                    Icons.Default.KeyboardArrowUp
                                },
                                contentDescription = toggleCd,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 四則計算機按鍵區：預設收合，點擊金額輸入條後以 M3 Expressive 彈簧展開
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 第一列：7 8 9 ÷
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CalcDigitKey("7", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("7")
                }
                CalcDigitKey("8", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("8")
                }
                CalcDigitKey("9", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("9")
                }
                CalcOperatorKey(
                    label = CalcOperator.DIVIDE.symbol,
                    tag = "calc_key_div",
                    contentDesc = stringResource(R.string.quick_entry_calc_div_cd),
                    modifier = Modifier.weight(1f)
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOperator(CalcOperator.DIVIDE)
                }
            }

            // 第二列：4 5 6 ×
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CalcDigitKey("4", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("4")
                }
                CalcDigitKey("5", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("5")
                }
                CalcDigitKey("6", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("6")
                }
                CalcOperatorKey(
                    label = CalcOperator.MULTIPLY.symbol,
                    tag = "calc_key_mul",
                    contentDesc = stringResource(R.string.quick_entry_calc_mul_cd),
                    modifier = Modifier.weight(1f)
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOperator(CalcOperator.MULTIPLY)
                }
            }

            // 第三列：1 2 3 -
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CalcDigitKey("1", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("1")
                }
                CalcDigitKey("2", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("2")
                }
                CalcDigitKey("3", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("3")
                }
                CalcOperatorKey(
                    label = CalcOperator.SUBTRACT.symbol,
                    tag = "calc_key_sub",
                    contentDesc = stringResource(R.string.quick_entry_calc_sub_cd),
                    modifier = Modifier.weight(1f)
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOperator(CalcOperator.SUBTRACT)
                }
            }

            // 第四列：C 0 00 ⌫ +
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CalcOperatorKey(
                    label = "C",
                    tag = "calc_key_clear",
                    contentDesc = stringResource(R.string.quick_entry_calc_clear_cd),
                    modifier = Modifier.weight(0.9f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClear()
                }
                CalcDigitKey("0", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("0")
                }
                CalcDigitKey("00", Modifier.weight(1f)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigit("00")
                }
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBackspace()
                    },
                    shapes = ButtonDefaults.shapesFor(48.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                        .testTag("calc_key_backspace")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = stringResource(R.string.quick_entry_calc_backspace_cd),
                        modifier = Modifier.size(18.dp)
                    )
                }
                CalcOperatorKey(
                    label = CalcOperator.ADD.symbol,
                    tag = "calc_key_add",
                    contentDesc = stringResource(R.string.quick_entry_calc_add_cd),
                    modifier = Modifier.weight(1f)
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOperator(CalcOperator.ADD)
                }
            }
                }
            }

            // 第五列操作列：有算式時優先顯示「=」＋「完成儲存」，避免 360dp 三鍵擠壓截斷「再記一筆」
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.hasOperator) {
                    val eqCd = stringResource(R.string.quick_entry_calc_equals_cd)
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvaluate()
                        },
                        shapes = ButtonDefaults.shapesFor(48.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = eqCd }
                            .testTag("calc_key_equals")
                    ) {
                        Text(
                            text = "=",
                            style = MaterialTheme.typography.titleLargeEmphasized.tabular()
                        )
                    }
                } else if (showSaveAndContinue) {
                    ExpressiveButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onSaveAndContinue()
                        },
                        enabled = canSave,
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("quick_entry_save_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
                        )
                        Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
                        Text(
                            text = stringResource(R.string.quick_entry_save_continue),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                ExpressiveButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onSaveDone()
                    },
                    enabled = canSave,
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("quick_entry_save_done_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
                    )
                    Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
                    Text(
                        text = stringResource(R.string.quick_entry_save_done),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcDigitKey(
    digit: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("calc_key_$digit")
    ) {
        Text(
            text = digit,
            style = MaterialTheme.typography.titleMediumEmphasized.tabular()
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcOperatorKey(
    label: String,
    tag: String,
    contentDesc: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(48.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = contentDesc }
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMediumEmphasized
        )
    }
}

@Preview(name = "QuickCalc EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickCalculatorKeypadPreviewEn() {
    InstallmentLedgerTheme {
        DailyQuickCalculatorKeypad(
            state = QuickCalculatorState(expression = "120+45", evaluatedAmount = 165L, hasOperator = true),
            accentColor = MaterialTheme.colorScheme.primary,
            canSave = true,
            showSaveAndContinue = true,
            onDigit = {},
            onOperator = {},
            onBackspace = {},
            onClear = {},
            onEvaluate = {},
            onSaveAndContinue = {},
            onSaveDone = {},
            expanded = true
        )
    }
}

@Preview(name = "QuickCalc ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickCalculatorKeypadPreviewZh() {
    InstallmentLedgerTheme {
        DailyQuickCalculatorKeypad(
            state = QuickCalculatorState(expression = "120", evaluatedAmount = 120L, hasOperator = false),
            accentColor = MaterialTheme.colorScheme.primary,
            canSave = true,
            showSaveAndContinue = true,
            onDigit = {},
            onOperator = {},
            onBackspace = {},
            onClear = {},
            onEvaluate = {},
            onSaveAndContinue = {},
            onSaveDone = {},
            expanded = true
        )
    }
}

@Preview(name = "QuickCalc Collapsed EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickCalculatorCollapsedPreviewEn() {
    InstallmentLedgerTheme {
        DailyQuickCalculatorKeypad(
            state = QuickCalculatorState(expression = "", evaluatedAmount = 0L, hasOperator = false),
            accentColor = MaterialTheme.colorScheme.primary,
            canSave = false,
            showSaveAndContinue = true,
            onDigit = {},
            onOperator = {},
            onBackspace = {},
            onClear = {},
            onEvaluate = {},
            onSaveAndContinue = {},
            onSaveDone = {},
            expanded = false
        )
    }
}

@Preview(name = "QuickCalc Collapsed ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickCalculatorCollapsedPreviewZh() {
    InstallmentLedgerTheme {
        DailyQuickCalculatorKeypad(
            state = QuickCalculatorState(expression = "", evaluatedAmount = 0L, hasOperator = false),
            accentColor = MaterialTheme.colorScheme.primary,
            canSave = false,
            showSaveAndContinue = true,
            onDigit = {},
            onOperator = {},
            onBackspace = {},
            onClear = {},
            onEvaluate = {},
            onSaveAndContinue = {},
            onSaveDone = {},
            expanded = false
        )
    }
}
