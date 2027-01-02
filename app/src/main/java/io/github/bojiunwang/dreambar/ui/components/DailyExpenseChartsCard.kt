package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategoryBreakdown
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseMonthlyTrendPoint
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DonutSlice
import java.text.NumberFormat
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 一般日常記帳圖表組裝卡片與視覺輔助對應
 * 套用模式：Composite Pattern + Reuse Shared M3 Expressive Chart Components
 *
 * 為什麼這樣設計（Why）：
 * 1. 本檔不重複手寫甜甜圈或長條圖 Canvas，直接組裝複用 `FinancialCharts.kt` 中的
 *    [ExpressiveDonutChartContent] 與 [ExpressiveMonthlyBarChart]，確保全 App 圖表動畫、
 *    觸覺回饋、無障礙語意與字級防溢位完全一致。
 * 2. 集中提供日常分類圖示、付款方式圖示與雙語標籤轉換，讓清單卡片、表單彈窗與統計圖表維持一致的視覺語言。
 */

enum class DailyChartTab {
    CATEGORY_DONUT,
    MONTHLY_TREND
}

/**
 * 依分類鍵值回傳直覺友善的 Material Symbols 圖示（自訂分類統一顯示星光徽章圖示）。
 */
fun dailyCategoryIcon(category: String): ImageVector = when (DailyExpenseCategory.findPresetOrNull(category)) {
    DailyExpenseCategory.FOOD -> Icons.Default.Restaurant
    DailyExpenseCategory.TRANSPORT -> Icons.Default.DirectionsBus
    DailyExpenseCategory.GROCERIES -> Icons.Default.LocalGroceryStore
    DailyExpenseCategory.SHOPPING -> Icons.Default.ShoppingBag
    DailyExpenseCategory.ENTERTAINMENT -> Icons.Default.SportsEsports
    DailyExpenseCategory.HEALTH -> Icons.Default.Favorite
    DailyExpenseCategory.HOUSING_BILLS -> Icons.Default.Home
    DailyExpenseCategory.LEARNING -> Icons.Default.School
    DailyExpenseCategory.OTHER -> Icons.Default.AutoAwesome
    null -> Icons.Default.AutoAwesome
}

/**
 * 依付款方式回傳對應 Material 圖示。
 */
fun dailyPaymentMethodIcon(method: DailyPaymentMethod): ImageVector = when (method) {
    DailyPaymentMethod.CASH -> Icons.Default.Payments
    DailyPaymentMethod.CREDIT_CARD -> Icons.Default.CreditCard
    DailyPaymentMethod.MOBILE_PAY -> Icons.Default.PhoneAndroid
    DailyPaymentMethod.BANK_TRANSFER -> Icons.Default.AccountBalance
}

/**
 * 依付款方式回傳多語系字串資源。
 */
@Composable
fun dailyPaymentMethodLabel(method: DailyPaymentMethod): String = when (method) {
    DailyPaymentMethod.CASH -> stringResource(R.string.daily_method_cash)
    DailyPaymentMethod.CREDIT_CARD -> stringResource(R.string.daily_method_credit_card)
    DailyPaymentMethod.MOBILE_PAY -> stringResource(R.string.daily_method_mobile_pay)
    DailyPaymentMethod.BANK_TRANSFER -> stringResource(R.string.daily_method_bank_transfer)
}

/**
 * 統一解析單筆日常支出的付款來源文字（清單視圖與月曆視圖共用）：
 * 具名信用卡顯示「銀行-卡名」、跨行錯配或未關聯則自動解除並顯示「銀行-未關聯信用卡」。
 */
@Composable
fun dailyExpensePaymentSourceLabel(
    expense: DailyExpense,
    account: BookkeepingAccount?,
    allAccounts: List<BookkeepingAccount> = emptyList()
): String {
    val resolvedAccount = if (allAccounts.isNotEmpty()) {
        val resolvedId = AccountBalanceEngine.resolveAccountIdForExpense(expense, allAccounts)
        allAccounts.firstOrNull { it.id == resolvedId }
    } else {
        account
    }
    val effectiveMethod = resolvedAccount?.type?.toDefaultPaymentMethod() ?: expense.paymentMethod
    val methodLabel = dailyPaymentMethodLabel(effectiveMethod)
    val unlinkedCardLabel = stringResource(R.string.daily_method_unlinked_credit_card)
    return AccountBalanceEngine.formatPaymentSourceLabel(
        paymentMethod = effectiveMethod,
        expenseBankName = expense.bankName,
        account = resolvedAccount,
        paymentMethodLabel = methodLabel,
        unlinkedCreditCardLabel = unlinkedCardLabel
    )
}

/**
 * 依分類鍵值解析目前語系之正向有趣分類名稱（預設分類走 strings.xml，自訂分類原樣呈現）。
 */
@Composable
fun dailyCategoryDisplayLabel(category: String, isEnglish: Boolean): String {
    val preset = DailyExpenseCategory.findPresetOrNull(category)
    return if (preset != null) {
        stringResource(preset.labelRes)
    } else {
        DailyExpenseCategory.displayLabel(category, isEnglish = isEnglish)
    }
}

/**
 * 依記帳帳戶類型回傳直覺 Material 圖示（共用帳戶頁、轉帳卡與快速記帳帳戶選擇器）。
 */
fun bookkeepingAccountIcon(
    type: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
): ImageVector = when (type) {
    io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CASH -> Icons.Default.Payments
    io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.BANK -> Icons.Default.AccountBalance
    io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.E_WALLET -> Icons.Default.PhoneAndroid
    io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CREDIT_CARD -> Icons.Default.CreditCard
    io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.INVESTMENT -> Icons.Default.BarChart
}

/**
 * 依分類鍵值從 Dream Bar 官方 `expressiveChartPalette()` 映射穩定且高對比的主題強調色，
 * 確保淺色 Pure Frost White 與深色 Deep Frost Night 皆柔和醒目、絕不硬編碼色票。
 */
@Composable
fun dailyCategoryAccentColor(category: String): androidx.compose.ui.graphics.Color {
    val palette = io.github.bojiunwang.dreambar.ui.theme.expressiveChartPalette()
    val preset = DailyExpenseCategory.findPresetOrNull(category)
    val index = preset?.ordinal ?: Math.floorMod(category.trim().lowercase().hashCode(), palette.size)
    return palette[index % palette.size]
}

/**
 * 一般日常記帳統計圖表卡片：支援切換「分類佔比」與「近 6 個月趨勢（含安心額度基準虛線）」。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailyExpenseChartsCard(
    breakdown: List<DailyExpenseCategoryBreakdown>,
    monthlyTrend: List<DailyExpenseMonthlyTrendPoint>,
    monthlyBudget: Long?,
    isEnglish: Boolean,
    onSelectTrendMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(DailyChartTab.CATEGORY_DONUT) }
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    ExpressiveCard(
        modifier = modifier.testTag("daily_expense_charts_card"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        ExpressiveSectionHeader(
            icon = if (activeTab == DailyChartTab.CATEGORY_DONUT) Icons.Default.DonutLarge else Icons.Default.BarChart,
            title = stringResource(R.string.daily_charts_title),
            subtitle = stringResource(R.string.daily_charts_subtitle),
            iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
        )

        Spacer(modifier = Modifier.height(12.dp))

        ExpressiveConnectedButtonGroup(
            items = DailyChartTab.entries,
            selectedItem = activeTab,
            onItemSelected = { activeTab = it },
            labelProvider = { tab ->
                when (tab) {
                    DailyChartTab.CATEGORY_DONUT -> stringResource(R.string.daily_chart_tab_category)
                    DailyChartTab.MONTHLY_TREND -> stringResource(R.string.daily_chart_tab_trend)
                }
            },
            tagProvider = { tab -> "daily_chart_tab_${tab.name.lowercase()}" },
            equalWeights = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        val chartFadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                fadeIn(chartFadeSpec) togetherWith fadeOut(chartFadeSpec)
            },
            label = "daily_chart_content"
        ) { tab ->
            when (tab) {
                DailyChartTab.CATEGORY_DONUT -> {
                    val labels = breakdown.map { dailyCategoryDisplayLabel(it.category, isEnglish) }
                    val countLabels = breakdown.map { stringResource(R.string.daily_expense_count_fmt, it.count) }
                    val slices = remember(breakdown, labels) {
                        breakdown.mapIndexed { idx, row ->
                            DonutSlice(
                                label = labels[idx],
                                amount = row.totalAmount,
                                percentage = row.ratio.coerceIn(0f, 1f),
                                colorIndex = idx
                            )
                        }
                    }
                    ExpressiveDonutChartContent(
                        slices = slices,
                        centerDefaultLabel = stringResource(R.string.daily_chart_total_label),
                        emptyHint = stringResource(R.string.daily_chart_empty_hint),
                        animationKey = slices,
                        centerSubtitleProvider = { idx, slice ->
                            val countLabel = countLabels.getOrNull(idx).orEmpty()
                            val pctText = "${(slice.percentage * 100f).roundToInt()}%"
                            if (countLabel.isNotEmpty()) "$pctText · $countLabel" else pctText
                        },
                        legendLeadingIconProvider = { idx, _ ->
                            breakdown.getOrNull(idx)?.let { dailyCategoryIcon(it.category) }
                        }
                    )
                }
                DailyChartTab.MONTHLY_TREND -> {
                    val barPoints = remember(monthlyTrend) {
                        monthlyTrend.map { point ->
                            ExpressiveMonthlyBarPoint(
                                key = point.yearMonthKey,
                                axisLabel = point.axisLabel,
                                amount = point.totalAmount,
                                isSelected = point.isSelectedMonth
                            )
                        }
                    }
                    ExpressiveMonthlyBarChart(
                        points = barPoints,
                        emptyHint = stringResource(R.string.daily_trend_empty_hint),
                        referenceLineAmount = monthlyBudget,
                        referenceLineLabel = monthlyBudget?.takeIf { it > 0L }?.let {
                            stringResource(R.string.daily_trend_budget_line_label, "NT$${numFmt.format(it)}")
                        },
                        canvasTag = "daily_trend_bar_canvas",
                        onSelectPoint = { point ->
                            DailyExpenseEngine.parseYearMonth(point.key)?.let(onSelectTrendMonth)
                        }
                    )
                }
            }
        }
    }
}
