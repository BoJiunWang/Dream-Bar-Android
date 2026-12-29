package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import kotlin.math.abs

/**
 * 檔案層級：UI / AI 帳單四合一審核（愛心公益與築巢房貸）行內編輯元件層
 * 套用模式：Composite Pattern + Stateless Hoisted Form Editors
 *
 * 為什麼這樣設計（Why）：
 * 1. `StatementReviewSection.kt` 已負責銀行設定、扣款狀態、日常小帳與分期審核卡片；
 *    將四合一歸屬切換器、愛心公益表單與築巢房貸（核對既有實繳 vs 建立全新房貸）編輯器獨立拆檔，
 *    可維持單檔精簡與高內聚，並讓測試與日後欄位擴充互不干擾。
 * 2. 所有欄位皆採純狀態提升（State Hoisting），改動立即回寫至 `ReviewableStatementItem`，
 *    並在核對既有房貸時即時透過 `MortgageAmortizationEngine` 預覽銀行實繳與公式月付差異。
 */

private const val NEW_MORTGAGE_CHIP_ID = "__NEW__"

/**
 * 四合一帳本歸屬切換器（日常小帳 / 圓夢分期 / 愛心公益 / 築巢房貸）。
 * 使用 `FlowRow` 搭配 M3 `FilterChip`（自動保留 48dp 觸控熱區），窄螢幕與大字體下零擠壓裁切。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatementDestinationSelector(
    itemId: String,
    selectedDestination: StatementTargetDestination,
    onSwitchDestination: (StatementTargetDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.statement_dest_selector_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatementTargetDestination.entries.forEach { dest ->
                val labelRes = when (dest) {
                    StatementTargetDestination.DAILY_EXPENSE -> R.string.statement_dest_daily
                    StatementTargetDestination.INSTALLMENT -> R.string.statement_dest_installment
                    StatementTargetDestination.CHARITY -> R.string.statement_dest_charity
                    StatementTargetDestination.MORTGAGE -> R.string.statement_dest_mortgage
                }
                ExpressiveSelectChip(
                    label = stringResource(labelRes),
                    selected = selectedDestination == dest,
                    onClick = { onSwitchDestination(dest) },
                    modifier = Modifier.testTag("statement_item_${itemId}_dest_${dest.name.lowercase()}")
                )
            }
        }
    }
}

/**
 * 愛心公益行內設定表單：選擇常態定額或單筆捐款、週期（月／季／年）、付款方式與扣款日。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatementCharityInlineEditor(
    item: ReviewableStatementItem,
    onUpdateItem: ((ReviewableStatementItem) -> ReviewableStatementItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val isUpdatingExisting = item.decision == StatementItemDecision.UPDATE_EXISTING &&
        item.matchInfo is StatementMatchInfo.ExistingCharity

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isUpdatingExisting) {
            Text(
                text = stringResource(R.string.statement_charity_kind_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExpressiveConnectedButtonGroup(
                items = listOf(CharityDonationKind.RECURRING, CharityDonationKind.ONE_TIME),
                selectedItem = item.charityKind,
                onItemSelected = { nextKind ->
                    onUpdateItem { cur ->
                        val nextFreq = if (nextKind == CharityDonationKind.ONE_TIME) {
                            CharityDonationFrequency.ONE_TIME
                        } else {
                            cur.charityFrequency.takeIf { it != CharityDonationFrequency.ONE_TIME }
                                ?: CharityDonationFrequency.MONTHLY
                        }
                        cur.copy(charityKind = nextKind, charityFrequency = nextFreq)
                    }
                },
                labelProvider = { kind ->
                    when (kind) {
                        CharityDonationKind.RECURRING -> stringResource(R.string.statement_charity_kind_recurring)
                        CharityDonationKind.ONE_TIME -> stringResource(R.string.statement_charity_kind_one_time)
                    }
                },
                tagProvider = { kind ->
                    "statement_item_${item.id}_charity_kind_${kind.name.lowercase()}"
                },
                onElevatedSurface = true,
                size = ExpressiveButtonSize.EXTRA_SMALL
            )

            if (item.charityKind == CharityDonationKind.RECURRING) {
                Text(
                    text = stringResource(R.string.statement_charity_freq_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val freqChoices = remember {
                    listOf(
                        CharityDonationFrequency.MONTHLY,
                        CharityDonationFrequency.QUARTERLY,
                        CharityDonationFrequency.YEARLY
                    )
                }
                ExpressiveSelectChipRow(
                    items = freqChoices,
                    isSelected = { item.charityFrequency == it },
                    labelProvider = { freq ->
                        when (freq) {
                            CharityDonationFrequency.MONTHLY -> stringResource(R.string.charity_freq_monthly)
                            CharityDonationFrequency.QUARTERLY -> stringResource(R.string.charity_freq_quarterly)
                            CharityDonationFrequency.YEARLY -> stringResource(R.string.charity_freq_yearly)
                            else -> stringResource(R.string.charity_freq_monthly)
                        }
                    },
                    onItemClick = { freq ->
                        onUpdateItem { it.copy(charityFrequency = freq) }
                    },
                    tagProvider = { freq ->
                        "statement_item_${item.id}_charity_freq_${freq.name.lowercase()}"
                    }
                )
            }
        }

        Text(
            text = stringResource(R.string.statement_charity_pay_method_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ExpressiveSelectChipRow(
            items = CharityPaymentMethod.entries,
            isSelected = { item.charityPaymentMethod == it },
            labelProvider = { method ->
                when (method) {
                    CharityPaymentMethod.CREDIT_CARD -> stringResource(R.string.charity_method_credit_card)
                    CharityPaymentMethod.BANK_TRANSFER -> stringResource(R.string.charity_method_bank_transfer)
                    CharityPaymentMethod.OTHER -> stringResource(R.string.charity_method_other)
                }
            },
            onItemClick = { method ->
                onUpdateItem { it.copy(charityPaymentMethod = method) }
            },
            tagProvider = { method ->
                "statement_item_${item.id}_charity_pay_${method.name.lowercase()}"
            }
        )

        if (item.charityKind == CharityDonationKind.RECURRING) {
            ExpressiveDayOfMonthField(
                day = item.charityDeductionDay,
                onDaySelected = { day ->
                    onUpdateItem { it.copy(charityDeductionDay = day) }
                },
                label = stringResource(R.string.statement_charity_deduction_day_label),
                fieldTestTag = "statement_item_${item.id}_charity_day_input",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * 築巢房貸行內設定表單：支援雙模式無縫切換：
 * 1. **核對既有房貸**：選定既有貸款，輸入／確認期數、實繳本金、實繳利息與扣款後餘額，並即時對照公式月付差異。
 * 2. **建立新房貸**：填寫原始核貸總本金、總期數（提供 20／30／40 年捷徑）、年利率、寬限期、還款方式與扣款日。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatementMortgageInlineEditor(
    item: ReviewableStatementItem,
    existingMortgages: List<MortgageLoan>,
    numFmt: NumberFormat,
    onUpdateItem: ((ReviewableStatementItem) -> ReviewableStatementItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedExistingLoan = remember(item.mortgageTargetLoanId, existingMortgages) {
        existingMortgages.firstOrNull { it.id == item.mortgageTargetLoanId }
    }
    val isNewMode = item.isNewMortgageMode || selectedExistingLoan == null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (existingMortgages.isNotEmpty()) {
            Text(
                text = stringResource(R.string.statement_mortgage_target_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val loanChoices = remember(existingMortgages) {
                existingMortgages.map { it.id } + listOf(NEW_MORTGAGE_CHIP_ID)
            }
            val newLoanLabel = stringResource(R.string.statement_mortgage_create_new_option)
            ExpressiveSelectChipRow(
                items = loanChoices,
                isSelected = { choiceId ->
                    if (choiceId == NEW_MORTGAGE_CHIP_ID) isNewMode
                    else !isNewMode && item.mortgageTargetLoanId == choiceId
                },
                labelProvider = { choiceId ->
                    if (choiceId == NEW_MORTGAGE_CHIP_ID) {
                        newLoanLabel
                    } else {
                        existingMortgages.firstOrNull { it.id == choiceId }?.loanName ?: newLoanLabel
                    }
                },
                onItemClick = { choiceId ->
                    if (choiceId == NEW_MORTGAGE_CHIP_ID) {
                        onUpdateItem { cur ->
                            cur.copy(
                                mortgageTargetLoanId = null,
                                decision = StatementItemDecision.ADD_NEW,
                                matchInfo = StatementMatchInfo.NewItem
                            )
                        }
                    } else {
                        val loan = existingMortgages.firstOrNull { it.id == choiceId } ?: return@ExpressiveSelectChipRow
                        val summary = MortgageAmortizationEngine.calculateSchedule(loan)
                        val targetYm = DailyExpenseEngine.parseLocalDate(item.transactionDate)
                            ?.let { "${it.year}-${it.monthValue.toString().padStart(2, '0')}" }
                        val resolvedPeriod = StatementReconciliationEngine.resolveMortgagePeriod(
                            loan = loan,
                            summary = summary,
                            explicitPeriod = null,
                            targetYearMonth = targetYm
                        )
                        val formulaPayment = summary.schedule.firstOrNull { it.period == resolvedPeriod }?.scheduledPayment
                            ?: summary.upcomingPeriodPayment
                        val alreadySame = loan.paymentOverrides.any {
                            it.period == resolvedPeriod && it.actualTotalPayment == item.amount
                        }
                        onUpdateItem { cur ->
                            cur.copy(
                                mortgageTargetLoanId = loan.id,
                                mortgagePeriod = resolvedPeriod,
                                decision = StatementItemDecision.UPDATE_EXISTING,
                                matchInfo = StatementMatchInfo.ExistingMortgage(
                                    existing = loan,
                                    matchedPeriod = resolvedPeriod,
                                    formulaPayment = formulaPayment,
                                    alreadyRecordedSamePayment = alreadySame
                                )
                            )
                        }
                    }
                },
                tagProvider = { choiceId ->
                    if (choiceId == NEW_MORTGAGE_CHIP_ID) {
                        "statement_item_${item.id}_mtg_new"
                    } else {
                        "statement_item_${item.id}_mtg_loan_$choiceId"
                    }
                }
            )
        }

        if (!isNewMode) {
            // 模式 A：核對既有房貸本期實繳（寫入 paymentOverrides 與銀行實繳差異診斷）
            val summary = remember(selectedExistingLoan) {
                MortgageAmortizationEngine.calculateSchedule(selectedExistingLoan)
            }
            val periodFormulaPayment = remember(summary, item.mortgagePeriod) {
                summary.schedule.firstOrNull { it.period == item.mortgagePeriod }?.scheduledPayment
                    ?: summary.upcomingPeriodPayment
            }
            val diff = item.amount - periodFormulaPayment

            ExpressiveSurfacePanel(
                shape = MaterialTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.statement_mortgage_formula_compare_fmt,
                                item.mortgagePeriod,
                                "NT$${numFmt.format(periodFormulaPayment)}"
                            ),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val diffLabel = when {
                        diff == 0L -> stringResource(R.string.statement_mortgage_diff_exact)
                        diff > 0L -> stringResource(
                            R.string.statement_mortgage_diff_higher_fmt,
                            "NT$${numFmt.format(diff)}"
                        )
                        else -> stringResource(
                            R.string.statement_mortgage_diff_lower_fmt,
                            "NT$${numFmt.format(abs(diff))}"
                        )
                    }
                    Text(
                        text = diffLabel,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = if (diff == 0L) {
                            MaterialTheme.semanticColors.paidOff
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                }
            }

            MortgageBreakdownFields(
                item = item,
                maxPeriod = selectedExistingLoan.totalMonths,
                showPeriodField = true,
                onUpdateItem = onUpdateItem
            )

            Text(
                text = stringResource(R.string.statement_mortgage_reconcile_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            // 模式 B：建立全新房貸
            var principalText by remember(item.id) {
                mutableStateOf(
                    if (item.mortgageNewLoanPrincipal > 0L) item.mortgageNewLoanPrincipal.toString() else ""
                )
            }
            var totalMonthsText by remember(item.id) {
                mutableStateOf(item.mortgageNewTotalMonths.toString())
            }
            var rateText by remember(item.id) {
                mutableStateOf(item.mortgageNewAnnualRate.toString())
            }
            var graceText by remember(item.id) {
                mutableStateOf(item.mortgageNewGraceMonths.toString())
            }

            LaunchedEffect(item.mortgageNewLoanPrincipal) {
                if (item.mortgageNewLoanPrincipal > 0L && principalText.toLongOrNull() != item.mortgageNewLoanPrincipal) {
                    principalText = item.mortgageNewLoanPrincipal.toString()
                }
            }
            LaunchedEffect(item.mortgageNewTotalMonths) {
                if (totalMonthsText.toIntOrNull() != item.mortgageNewTotalMonths) {
                    totalMonthsText = item.mortgageNewTotalMonths.toString()
                }
            }

            val principalInvalid = item.mortgageNewLoanPrincipal <= 0L
            ExpressiveTextField(
                value = principalText,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(10)
                    principalText = digits
                    val parsed = digits.toLongOrNull() ?: 0L
                    onUpdateItem { it.copy(mortgageNewLoanPrincipal = parsed) }
                },
                label = stringResource(R.string.statement_mortgage_new_principal_label),
                placeholder = "10000000",
                isError = principalInvalid,
                supportingText = if (principalInvalid) {
                    stringResource(R.string.statement_mortgage_principal_required)
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("statement_item_${item.id}_mtg_principal_input")
            )

            // 常見貸款年期快速晶片（20 / 30 / 40 年）
            val termPresets = remember { listOf(240, 360, 480) }
            ExpressiveSelectChipRow(
                items = termPresets,
                isSelected = { item.mortgageNewTotalMonths == it },
                labelProvider = { months ->
                    stringResource(R.string.statement_mortgage_term_preset_fmt, months / 12, months)
                },
                onItemClick = { months ->
                    totalMonthsText = months.toString()
                    onUpdateItem { it.copy(mortgageNewTotalMonths = months) }
                },
                tagProvider = { months -> "statement_item_${item.id}_mtg_term_$months" }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val monthsInvalid = item.mortgageNewTotalMonths !in 1..MortgageAmortizationEngine.MAX_MONTHS
                ExpressiveTextField(
                    value = totalMonthsText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        totalMonthsText = digits
                        // 清空或超出合法範圍時同步寫入 0，確保紅字提示與 isDraftValidForCommit 即時攔截匯入
                        val parsed = digits.toIntOrNull()
                            ?.takeIf { it in 1..MortgageAmortizationEngine.MAX_MONTHS }
                            ?: 0
                        onUpdateItem { it.copy(mortgageNewTotalMonths = parsed) }
                    },
                    label = stringResource(R.string.statement_mortgage_new_months_label),
                    isError = monthsInvalid,
                    supportingText = if (monthsInvalid) {
                        stringResource(R.string.statement_mortgage_months_invalid)
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("statement_item_${item.id}_mtg_months_input")
                )
                val rateInvalid = item.mortgageNewAnnualRate < 0.05 || item.mortgageNewAnnualRate > 30.0
                ExpressiveTextField(
                    value = rateText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' }.take(6)
                        rateText = cleaned
                        // 清空或超出合法範圍時同步寫入 0.0，避免靜默退回舊預設利率 2.185%
                        val parsed = cleaned.toDoubleOrNull()
                            ?.takeIf { it in 0.05..30.0 }
                            ?: 0.0
                        onUpdateItem { it.copy(mortgageNewAnnualRate = parsed) }
                    },
                    label = stringResource(R.string.statement_mortgage_new_rate_label),
                    placeholder = "2.185",
                    isError = rateInvalid,
                    supportingText = if (rateInvalid) {
                        stringResource(R.string.statement_mortgage_rate_invalid)
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("statement_item_${item.id}_mtg_rate_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveTextField(
                    value = graceText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        graceText = digits
                        val parsed = digits.toIntOrNull() ?: 0
                        onUpdateItem {
                            it.copy(
                                mortgageNewGraceMonths = parsed.coerceIn(
                                    0,
                                    (it.mortgageNewTotalMonths - 1).coerceAtLeast(0)
                                )
                            )
                        }
                    },
                    label = stringResource(R.string.statement_mortgage_new_grace_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                ExpressiveDayOfMonthField(
                    day = item.mortgageNewPaymentDay,
                    onDaySelected = { day ->
                        onUpdateItem { it.copy(mortgageNewPaymentDay = day) }
                    },
                    label = stringResource(R.string.statement_mortgage_new_pay_day_label),
                    fieldTestTag = "statement_item_${item.id}_mtg_day_input",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(R.string.statement_mortgage_repayment_method_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExpressiveConnectedButtonGroup(
                items = listOf(
                    MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
                    MortgageRepaymentMethod.EQUAL_PRINCIPAL
                ),
                selectedItem = item.mortgageNewRepaymentMethod,
                onItemSelected = { method ->
                    onUpdateItem { it.copy(mortgageNewRepaymentMethod = method) }
                },
                labelProvider = { method ->
                    when (method) {
                        MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT ->
                            stringResource(R.string.mortgage_method_equal_total)
                        MortgageRepaymentMethod.EQUAL_PRINCIPAL ->
                            stringResource(R.string.mortgage_method_equal_principal)
                    }
                },
                tagProvider = { method ->
                    "statement_item_${item.id}_mtg_method_${method.name.lowercase()}"
                },
                onElevatedSurface = true,
                size = ExpressiveButtonSize.EXTRA_SMALL
            )

            // 若通知單同時解析出本期本息，也保留檢視與調整
            if (item.mortgageActualPrincipal != null || item.mortgageActualInterest != null || item.mortgageEndingPrincipal != null) {
                Spacer(modifier = Modifier.height(2.dp))
                MortgageBreakdownFields(
                    item = item,
                    maxPeriod = item.mortgageNewTotalMonths,
                    showPeriodField = false,
                    onUpdateItem = onUpdateItem
                )
            }
        }
    }
}

/** 房貸通知單本期本金、利息、期末餘額與期數的可編輯欄位組。 */
@Composable
private fun MortgageBreakdownFields(
    item: ReviewableStatementItem,
    maxPeriod: Int,
    showPeriodField: Boolean,
    onUpdateItem: ((ReviewableStatementItem) -> ReviewableStatementItem) -> Unit
) {
    var periodText by remember(item.id) { mutableStateOf(item.mortgagePeriod.toString()) }
    var principalText by remember(item.id) {
        mutableStateOf(item.mortgageActualPrincipal?.toString().orEmpty())
    }
    var interestText by remember(item.id) {
        mutableStateOf(item.mortgageActualInterest?.toString().orEmpty())
    }
    var endingText by remember(item.id) {
        mutableStateOf(item.mortgageEndingPrincipal?.toString().orEmpty())
    }

    LaunchedEffect(item.mortgagePeriod) {
        if (periodText.toIntOrNull() != item.mortgagePeriod) {
            periodText = item.mortgagePeriod.toString()
        }
    }

    if (showPeriodField) {
        ExpressiveTextField(
            value = periodText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(3)
                periodText = digits
                val parsed = digits.toIntOrNull() ?: return@ExpressiveTextField
                if (parsed in 1..maxPeriod.coerceAtLeast(1)) {
                    onUpdateItem { it.copy(mortgagePeriod = parsed) }
                }
            },
            label = stringResource(R.string.statement_mortgage_period_label),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("statement_item_${item.id}_mtg_period_input")
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExpressiveTextField(
            value = principalText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(9)
                principalText = digits
                onUpdateItem { it.copy(mortgageActualPrincipal = digits.toLongOrNull()) }
            },
            label = stringResource(R.string.statement_mortgage_actual_principal_label),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .testTag("statement_item_${item.id}_mtg_actual_principal_input")
        )
        ExpressiveTextField(
            value = interestText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(9)
                interestText = digits
                onUpdateItem { it.copy(mortgageActualInterest = digits.toLongOrNull()) }
            },
            label = stringResource(R.string.statement_mortgage_actual_interest_label),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .testTag("statement_item_${item.id}_mtg_actual_interest_input")
        )
    }

    ExpressiveTextField(
        value = endingText,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(10)
            endingText = digits
            onUpdateItem { it.copy(mortgageEndingPrincipal = digits.toLongOrNull()) }
        },
        label = stringResource(R.string.statement_mortgage_ending_principal_label),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("statement_item_${item.id}_mtg_ending_principal_input")
    )
}

@Composable
private fun StatementCharityMortgageEditorsPreviewContent(isEnglish: Boolean) {
    val numFmt = remember { NumberFormat.getIntegerInstance(java.util.Locale.US) }
    val charityItem = ReviewableStatementItem(
        id = "prev-charity",
        title = if (isEnglish) "World Vision Taiwan" else "台灣世界展望會",
        amount = 1_000L,
        transactionDate = "2026-05-10",
        originalKind = StatementLineKind.CHARITY,
        targetDestination = StatementTargetDestination.CHARITY,
        currentPeriod = 1,
        totalPeriods = 1,
        remainingPeriods = 1,
        totalInstallmentAmount = 1_000L,
        dailyCategory = DailyExpenseCategory.OTHER.name,
        installmentCategory = InstallmentCategory.OTHER.name,
        notes = "",
        matchInfo = StatementMatchInfo.NewItem,
        decision = StatementItemDecision.ADD_NEW,
        charityKind = CharityDonationKind.RECURRING,
        charityFrequency = CharityDonationFrequency.MONTHLY,
        charityPaymentMethod = CharityPaymentMethod.CREDIT_CARD,
        charityDeductionDay = 10
    )
    val newMortgageItem = ReviewableStatementItem(
        id = "prev-mtg",
        title = if (isEnglish) "New Home Loan" else "新屋房貸",
        amount = 38_500L,
        transactionDate = "2026-05-15",
        originalKind = StatementLineKind.MORTGAGE,
        targetDestination = StatementTargetDestination.MORTGAGE,
        currentPeriod = 1,
        totalPeriods = 1,
        remainingPeriods = 1,
        totalInstallmentAmount = 38_500L,
        dailyCategory = DailyExpenseCategory.OTHER.name,
        installmentCategory = InstallmentCategory.OTHER.name,
        notes = "",
        matchInfo = StatementMatchInfo.NewItem,
        decision = StatementItemDecision.ADD_NEW,
        mortgageNewLoanPrincipal = 0L,
        mortgageNewTotalMonths = 360,
        mortgageNewAnnualRate = 2.185,
        mortgageNewPaymentDay = 15,
        mortgageActualPrincipal = 20_500L,
        mortgageActualInterest = 18_000L
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatementDestinationSelector(
                    itemId = charityItem.id,
                    selectedDestination = charityItem.targetDestination,
                    onSwitchDestination = {}
                )
                StatementCharityInlineEditor(item = charityItem, onUpdateItem = {})
            }
        }
        ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatementDestinationSelector(
                    itemId = newMortgageItem.id,
                    selectedDestination = newMortgageItem.targetDestination,
                    onSwitchDestination = {}
                )
                StatementMortgageInlineEditor(
                    item = newMortgageItem,
                    existingMortgages = emptyList(),
                    numFmt = numFmt,
                    onUpdateItem = {}
                )
            }
        }
    }
}

@Preview(name = "4-Way Charity & Mortgage Editors (zh-TW)", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 1280)
@Composable
private fun StatementCharityMortgageEditorsPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.ZH_TW) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            StatementCharityMortgageEditorsPreviewContent(isEnglish = false)
        }
    }
}

@Preview(name = "4-Way Charity & Mortgage Editors (en)", locale = "en", showBackground = true, widthDp = 412, heightDp = 1280)
@Composable
private fun StatementCharityMortgageEditorsPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.EN) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            StatementCharityMortgageEditorsPreviewContent(isEnglish = true)
        }
    }
}
