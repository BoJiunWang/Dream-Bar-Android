package io.github.bojiunwang.dreambar.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.toDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：Widget / 夢想儀表板 Material You 自適應桌面小工具（Jetpack Glance 1.2）
 * 套用模式：Responsive Composition + Per-Widget Preferences State
 * 原生 API：Jetpack Glance (`GlanceAppWidget`, `SizeMode.Responsive`, `GlanceTheme`, `PreferencesGlanceStateDefinition`)
 *
 * 為什麼這樣設計（Why）：
 * 1. 採用 `SizeMode.Responsive` 定義 2×2、4×2、4×4 三組斷點，一次交付三份對應佈局供系統桌面流暢縮放不閃爍。
 * 2. 全面透過 `GlanceTheme`（不寫死色碼）自動承接 Android Material You 系統動態桌布配色與深淺模式。
 * 3. 在 `provideGlance` 階段於 IO 執行緒一次性讀完本地 Room 資料，再於 `provideContent` 中依每張小工具獨立的
 *    `DreamWidgetDisplayConfig` 動態投影快照與重排畫面，確保長按重新設定或工具箱改模板時秒級生效。
 */
class DreamDashboardGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, WIDE_SIZE, EXPANDED_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val savedLanguage = LocaleHelper.getSavedLanguage(appContext)
        val localizedContext = LocaleHelper.wrapContext(appContext, savedLanguage)
        val defaultConfig = PreferencesRepository(appContext).loadDefaultWidgetConfig()

        // 一次讀取當前帳號（或訪客）的 Room 資料，避免在 provideContent 中觸發任何 I/O
        val rawData = withContext(Dispatchers.IO) {
            FirebaseStartupGuard.ensureFirebaseInitialized(appContext)
            val ownerScope = FirebaseStartupGuard.safeFirebaseAuth()?.currentUser?.uid
                ?.takeIf { it.isNotBlank() }
                ?: LedgerDatabase.GUEST_SCOPE
            val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
            WidgetRawLedgerData(
                installments = dao.getInstallmentsOnce(ownerScope).map { it.toDomain() },
                bankSettings = dao.getBankSettingsOnce(ownerScope).map { it.toDomain() },
                mortgages = dao.getMortgagesOnce(ownerScope).map { it.toDomain() },
                referenceDate = LocalDate.now(),
                updatedTimeText = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
            )
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val config = DreamWidgetStateKeys.readDisplayConfig(prefs, fallbackDefault = defaultConfig)
            val snapshot = DreamWidgetDataProvider.buildSnapshot(
                installments = rawData.installments,
                bankSettings = rawData.bankSettings,
                mortgages = rawData.mortgages,
                includeMortgages = config.includeMortgages,
                referenceDate = rawData.referenceDate,
                updatedTimeText = rawData.updatedTimeText
            )

            GlanceTheme {
                DreamDashboardWidgetContent(
                    context = localizedContext,
                    snapshot = snapshot,
                    config = config
                )
            }
        }
    }

    companion object {
        val COMPACT_SIZE = DpSize(130.dp, 130.dp)
        val WIDE_SIZE = DpSize(250.dp, 130.dp)
        val EXPANDED_SIZE = DpSize(250.dp, 250.dp)
    }
}

private data class WidgetRawLedgerData(
    val installments: List<io.github.bojiunwang.dreambar.domain.model.InstallmentItem>,
    val bankSettings: List<io.github.bojiunwang.dreambar.domain.model.BankSetting>,
    val mortgages: List<io.github.bojiunwang.dreambar.domain.model.MortgageLoan>,
    val referenceDate: LocalDate,
    val updatedTimeText: String
)

@Composable
private fun DreamDashboardWidgetContent(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig
) {
    val size = LocalSize.current
    val isWide = size.width >= 230.dp
    val isTall = size.height >= 220.dp
    val numFmt = NumberFormat.getNumberInstance(Locale.US)

    val openDashboardAction = actionStartActivity(DreamWidgetIntentContract.createDashboardIntent(context))
    val quickAddAction = actionStartActivity(DreamWidgetIntentContract.createQuickAddIntent(context))
    val refreshAction = actionRunCallback<RefreshDreamWidgetAction>()

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .padding(if (isWide) 14.dp else 12.dp)
            .clickable(openDashboardAction)
    ) {
        WidgetHeaderRow(
            context = context,
            snapshot = snapshot,
            config = config,
            isWide = isWide,
            onRefresh = refreshAction,
            onQuickAdd = quickAddAction
        )

        Spacer(modifier = GlanceModifier.height(if (isTall) 10.dp else 8.dp))

        if (!snapshot.hasAnyRecord) {
            WidgetEmptyBody(
                context = context,
                isWide = isWide,
                onQuickAdd = quickAddAction
            )
        } else if (isTall) {
            ExpandedDashboardBody(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt
            )
        } else if (isWide) {
            WideDashboardBody(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt
            )
        } else {
            CompactDashboardBody(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt
            )
        }
    }
}

@Composable
private fun WidgetHeaderRow(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    isWide: Boolean,
    onRefresh: Action,
    onQuickAdd: Action
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_stat_ledger),
            contentDescription = context.getString(R.string.widget_dashboard_title),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(20.dp)
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = context.getString(R.string.widget_dashboard_title),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = if (isWide) 13.sp else 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (isWide && snapshot.hasAnyRecord) {
                val subtitle = if (snapshot.isAllPaidOff) {
                    context.getString(R.string.kpi_all_clear)
                } else {
                    context.getString(
                        R.string.widget_header_active_summary,
                        snapshot.activeCount,
                        snapshot.updatedTimeText
                    )
                }
                Text(
                    text = subtitle,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }

        if (config.showQuickActions) {
            val buttonSize = if (isWide) 32.dp else 28.dp
            val iconSize = if (isWide) 17.dp else 15.dp
            WidgetIconPillButton(
                iconRes = R.drawable.ic_widget_refresh,
                contentDescription = context.getString(R.string.widget_action_refresh),
                backgroundColor = GlanceTheme.colors.secondaryContainer,
                tintColor = GlanceTheme.colors.onSecondaryContainer,
                buttonSize = buttonSize,
                iconSize = iconSize,
                onClick = onRefresh
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            WidgetIconPillButton(
                iconRes = R.drawable.ic_widget_add,
                contentDescription = context.getString(R.string.widget_action_quick_add),
                backgroundColor = GlanceTheme.colors.primary,
                tintColor = GlanceTheme.colors.onPrimary,
                buttonSize = buttonSize,
                iconSize = iconSize,
                onClick = onQuickAdd
            )
        }
    }
}

@Composable
private fun WidgetIconPillButton(
    iconRes: Int,
    contentDescription: String,
    backgroundColor: ColorProvider,
    tintColor: ColorProvider,
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: Action
) {
    Box(
        modifier = GlanceModifier
            .size(buttonSize)
            .cornerRadius(buttonSize / 2)
            .background(backgroundColor)
            .clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(tintColor),
            modifier = GlanceModifier.size(iconSize)
        )
    }
}

@Composable
private fun WidgetEmptyBody(
    context: Context,
    isWide: Boolean,
    onQuickAdd: Action
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.surfaceVariant)
            .padding(12.dp)
            .clickable(onQuickAdd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = context.getString(R.string.widget_empty_title),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = if (isWide) 13.sp else 12.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = context.getString(R.string.widget_empty_cta),
            style = TextStyle(
                color = GlanceTheme.colors.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 2
        )
    }
}

/**
 * 2×2 精巧方塊排版：依使用者勾選模組自動挑選最高優先項目，絕不因關閉特定項目而留白。
 */
@Composable
private fun CompactDashboardBody(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    val hasPrimaryKpi = config.showMonthlyDue || config.showRemainingDebt
    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (config.showMonthlyDue) {
            WidgetCompactKpiTile(
                label = context.getString(R.string.kpi_monthly_due),
                value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                backgroundColor = GlanceTheme.colors.secondaryContainer,
                labelColor = GlanceTheme.colors.onSecondaryContainer,
                valueColor = GlanceTheme.colors.onSecondaryContainer,
                valueSizeSp = 17
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
        } else if (config.showRemainingDebt) {
            WidgetCompactKpiTile(
                label = context.getString(R.string.kpi_remaining_debt),
                value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                backgroundColor = GlanceTheme.colors.surfaceVariant,
                labelColor = GlanceTheme.colors.onSurfaceVariant,
                valueColor = GlanceTheme.colors.onSurface,
                valueSizeSp = 17
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
        }

        if (config.showMonthlyDue && config.showRemainingDebt) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_label_remaining_short),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
        }

        if (config.showProgressBar) {
            val pct = (snapshot.overallProgress * 100f).roundToInt()
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinearProgressIndicator(
                    progress = snapshot.overallProgress,
                    modifier = GlanceModifier.defaultWeight().height(6.dp),
                    color = GlanceTheme.colors.primary,
                    backgroundColor = GlanceTheme.colors.surfaceVariant
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "$pct%",
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
        }

        if (config.showEstimatedPayoff) {
            val payoffText = snapshot.estimatedPayoffMonth ?: context.getString(R.string.kpi_all_clear)
            Text(
                text = context.getString(R.string.widget_payoff_compact_fmt, payoffText),
                style = TextStyle(
                    color = GlanceTheme.colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        } else if (config.showNextMonthFreed) {
            Text(
                text = context.getString(
                    R.string.kpi_next_month_freed,
                    "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                ),
                style = TextStyle(
                    color = GlanceTheme.colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }

        // 若使用者未勾選上方 KPI，於 2×2 直接呈現近期銀行帳單摘要
        if (!hasPrimaryKpi && config.showBankSummary) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            WidgetBankSummaryList(
                context = context,
                banks = snapshot.upcomingBanks.take(2),
                numFmt = numFmt,
                compact = true
            )
        }
    }
}

/**
 * 4×2 寬幅摘要卡排版：雙欄 KPI 自動延展，底部依設定整合進度條、預估繳清月或下月釋放額。
 */
@Composable
private fun WideDashboardBody(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
    val showMilestoneFooter = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed

    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (showAnyKpi) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showMonthlyDue) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_monthly_due),
                        value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        labelColor = GlanceTheme.colors.onSecondaryContainer,
                        valueColor = GlanceTheme.colors.onSecondaryContainer,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                if (config.showMonthlyDue && config.showRemainingDebt) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                }
                if (config.showRemainingDebt) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_remaining_debt),
                        value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        labelColor = GlanceTheme.colors.onSurfaceVariant,
                        valueColor = GlanceTheme.colors.onSurface,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
        }

        if (showAnyKpi && showMilestoneFooter) {
            Spacer(modifier = GlanceModifier.height(8.dp))
        }

        if (showMilestoneFooter) {
            WidgetProgressMilestoneStrip(
                context = context,
                snapshot = snapshot,
                config = config,
                numFmt = numFmt
            )
        }

        // 當使用者關閉 KPI 或進度列並啟用銀行帳單時，於寬版直接呈現精簡銀行清單
        if (config.showBankSummary && (!showAnyKpi || !showMilestoneFooter)) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            WidgetBankSummaryList(
                context = context,
                banks = snapshot.upcomingBanks.take(if (!showAnyKpi) 3 else 2),
                numFmt = numFmt,
                compact = true
            )
        }
    }
}

/**
 * 4×4 完整儀表板展開排版：完整顯示已啟用的雙 KPI、進度里程碑卡與近期銀行帳單清單。
 */
@Composable
private fun ExpandedDashboardBody(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
    val showMilestone = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed

    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (showAnyKpi) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showMonthlyDue) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_monthly_due),
                        value = "NT$${numFmt.format(snapshot.monthlyDueTotal)}",
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        labelColor = GlanceTheme.colors.onSecondaryContainer,
                        valueColor = GlanceTheme.colors.onSecondaryContainer,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                if (config.showMonthlyDue && config.showRemainingDebt) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                }
                if (config.showRemainingDebt) {
                    WidgetKpiCard(
                        label = context.getString(R.string.kpi_remaining_debt),
                        value = "NT$${numFmt.format(snapshot.remainingDebtTotal)}",
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                        labelColor = GlanceTheme.colors.onSurfaceVariant,
                        valueColor = GlanceTheme.colors.onSurface,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(10.dp))
        }

        if (showMilestone) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(16.dp)
                    .background(GlanceTheme.colors.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.showProgressBar) {
                        val pct = (snapshot.overallProgress * 100f).roundToInt()
                        Text(
                            text = context.getString(R.string.widget_progress_label_fmt, pct),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                    } else {
                        Spacer(modifier = GlanceModifier.defaultWeight())
                    }
                    if (config.showEstimatedPayoff) {
                        val payoff = snapshot.estimatedPayoffMonth ?: context.getString(R.string.kpi_all_clear)
                        Text(
                            text = context.getString(R.string.widget_payoff_compact_fmt, payoff),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
                if (config.showProgressBar) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = snapshot.overallProgress,
                        modifier = GlanceModifier.fillMaxWidth().height(7.dp),
                        color = GlanceTheme.colors.primary,
                        backgroundColor = GlanceTheme.colors.surface
                    )
                }
                if (config.showNextMonthFreed) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = context.getString(
                            R.string.kpi_next_month_freed,
                            "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                        ),
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(10.dp))
        }

        if (config.showBankSummary) {
            val bankLimit = when {
                !showAnyKpi && !showMilestone -> 5
                !showAnyKpi || !showMilestone -> 4
                else -> 3
            }
            Text(
                text = context.getString(R.string.widget_upcoming_banks_title),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            WidgetBankSummaryList(
                context = context,
                banks = snapshot.upcomingBanks.take(bankLimit),
                numFmt = numFmt,
                compact = false
            )
        }
    }
}

@Composable
private fun WidgetCompactKpiTile(
    label: String,
    value: String,
    backgroundColor: ColorProvider,
    labelColor: ColorProvider,
    valueColor: ColorProvider,
    valueSizeSp: Int
) {
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .cornerRadius(14.dp)
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = TextStyle(color = labelColor, fontSize = 10.sp),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        Text(
            text = value,
            style = TextStyle(
                color = valueColor,
                fontSize = valueSizeSp.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetKpiCard(
    label: String,
    value: String,
    backgroundColor: ColorProvider,
    labelColor: ColorProvider,
    valueColor: ColorProvider,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .cornerRadius(16.dp)
            .background(backgroundColor)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = labelColor,
                fontSize = 11.sp
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(3.dp))
        Text(
            text = value,
            style = TextStyle(
                color = valueColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetProgressMilestoneStrip(
    context: Context,
    snapshot: DreamWidgetSnapshot,
    config: DreamWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .cornerRadius(14.dp)
            .background(GlanceTheme.colors.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (config.showProgressBar) {
            val pct = (snapshot.overallProgress * 100f).roundToInt()
            Text(
                text = "$pct%",
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            LinearProgressIndicator(
                progress = snapshot.overallProgress,
                modifier = GlanceModifier.defaultWeight().height(6.dp),
                color = GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.surface
            )
        }
        if (config.showEstimatedPayoff) {
            if (config.showProgressBar) Spacer(modifier = GlanceModifier.width(8.dp))
            val payoff = snapshot.estimatedPayoffMonth ?: context.getString(R.string.kpi_all_clear)
            Text(
                text = context.getString(R.string.widget_payoff_compact_fmt, payoff),
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        } else if (config.showNextMonthFreed) {
            if (config.showProgressBar) Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = context.getString(
                    R.string.kpi_next_month_freed,
                    "NT$${numFmt.format(snapshot.nextMonthFreedAmount)}"
                ),
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WidgetBankSummaryList(
    context: Context,
    banks: List<DreamWidgetBankItem>,
    numFmt: NumberFormat,
    compact: Boolean
) {
    if (banks.isEmpty()) {
        Text(
            text = context.getString(R.string.widget_upcoming_banks_empty),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp
            ),
            maxLines = 1
        )
        return
    }

    Column(modifier = GlanceModifier.fillMaxWidth()) {
        banks.forEachIndexed { index, bank ->
            if (index > 0) {
                Spacer(modifier = GlanceModifier.height(if (compact) 4.dp else 6.dp))
            }
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(12.dp)
                    .background(GlanceTheme.colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = if (compact) 5.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = bank.bankName,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = if (compact) 11.sp else 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    if (!compact) {
                        val dueLabel = bank.paymentDueDay?.let {
                            context.getString(R.string.widget_bank_due_day_fmt, it)
                        } ?: context.getString(R.string.widget_bank_due_day_unset)
                        Text(
                            text = dueLabel,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 10.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "NT$${numFmt.format(bank.monthlyDue)}",
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = if (compact) 11.sp else 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
