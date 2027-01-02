package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.BalancePoint
import io.github.bojiunwang.dreambar.domain.model.DonutDimension
import io.github.bojiunwang.dreambar.domain.model.DonutSlice
import io.github.bojiunwang.dreambar.domain.model.TimelineRange
import io.github.bojiunwang.dreambar.ui.theme.expressiveChartPalette
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 財務視覺化互動圖表元件（完整 Material Design 3 Expressive 版本）
 * 套用模式：Composite Pattern + State Hoisting + M3 Expressive Physics Springs
 * 原生 API：Jetpack Compose Canvas、MaterialTheme.motionScheme、AnimatedContent、pointerInput
 *
 * 為什麼這樣設計（Why）：
 * 全圖表遵循 Material Design 3 Expressive 物理彈簧動效（slowSpatialSpec / defaultSpatialSpec /
 * fastSpatialSpec / fastEffectsSpec）：甜甜圈展開、分區選中弧線膨脹、圖例形變膠囊、曲線進場與
 * 月份選擇指示器皆採用真實彈簧物理過渡與觸覺回饋，提供流暢自然的財務視覺化體驗。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InteractiveDonutChartCard(
    slices: List<DonutSlice>,
    selectedDimension: DonutDimension,
    onDimensionChange: (DonutDimension) -> Unit,
    modifier: Modifier = Modifier
) {
    ExpressiveCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        ExpressiveSectionHeader(
            icon = Icons.Default.DonutLarge,
            title = stringResource(R.string.chart_donut_title),
            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
        )

        Spacer(modifier = Modifier.height(14.dp))

        // M3 Expressive Connected Button Group：銀行 / 分類 / 項目
        ExpressiveConnectedButtonGroup(
            items = DonutDimension.entries,
            selectedItem = selectedDimension,
            onItemSelected = onDimensionChange,
            labelProvider = { dim ->
                val labelRes = when (dim) {
                    DonutDimension.BANK -> R.string.chart_dim_bank
                    DonutDimension.CATEGORY -> R.string.chart_dim_category
                    DonutDimension.ITEM -> R.string.chart_dim_item
                }
                stringResource(labelRes)
            },
            tagProvider = { dim -> "donut_dim_${dim.name.lowercase()}" },
            equalWeights = true
        )

        Spacer(modifier = Modifier.height(18.dp))

        ExpressiveDonutChartContent(
            slices = slices,
            centerDefaultLabel = stringResource(R.string.kpi_remaining_debt),
            emptyHint = stringResource(R.string.bank_summary_empty),
            animationKey = slices to selectedDimension
        )
    }
}

/**
 * 共用月度長條圖資料點（供 [ExpressiveMonthlyBarChart] 跨模組複用）。
 */
@Immutable
data class ExpressiveMonthlyBarPoint(
    val key: String,
    val axisLabel: String,
    val amount: Long,
    val isSelected: Boolean = false
)

/**
 * 共用 M3 Expressive 互動甜甜圈圖與圖例列表。
 *
 * 為什麼這樣設計（Why）：
 * 將夢想總覽與日常小帳原本重複實作的甜甜圈 Canvas 與圖例列收斂為單一來源，
 * 統一享有 `slowSpatialSpec` 進場展開、`TextAutoSize` 中心防溢位、Shape-Morphing（14dp↔22dp）
 * 與 `Role.RadioButton` 無障礙語意，避免多處畫面各自維護導致視覺與互動分歧。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveDonutChartContent(
    slices: List<DonutSlice>,
    centerDefaultLabel: String,
    emptyHint: String,
    modifier: Modifier = Modifier,
    animationKey: Any = slices,
    centerSubtitleProvider: ((index: Int, slice: DonutSlice) -> String)? = null,
    legendLeadingIconProvider: ((index: Int, slice: DonutSlice) -> ImageVector?)? = null
) {
    val motion = MaterialTheme.motionScheme
    val reducedMotion = MaterialTheme.reducedMotion
    val chartPalette = expressiveChartPalette()
    val haptics = LocalHapticFeedback.current
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var selectedIndex by remember(animationKey) { mutableIntStateOf(-1) }
    val sweepAnim = remember(animationKey) { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(animationKey, reducedMotion) {
        if (reducedMotion) {
            sweepAnim.snapTo(1f)
        } else {
            sweepAnim.snapTo(0f)
            sweepAnim.animateTo(1f, animationSpec = motion.slowSpatialSpec())
        }
    }

    val sliceFocusProgress = slices.mapIndexed { idx, slice ->
        key(slice.label, idx) {
            animateFloatAsState(
                targetValue = if (idx == selectedIndex) 1f else 0f,
                animationSpec = motion.fastSpatialSpec(),
                label = "donut_slice_focus_$idx"
            ).value
        }
    }

    val totalAmount = remember(slices) { slices.sumOf { it.amount } }
    val highlighted = slices.getOrNull(selectedIndex)

    Column(modifier = modifier.fillMaxWidth()) {
        if (slices.isEmpty()) {
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
            )
            return@Column
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
            contentAlignment = Alignment.Center
        ) {
            val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            Canvas(
                modifier = Modifier
                    .size(204.dp)
                    .pointerInput(slices) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dist = hypot(offset.x - cx, offset.y - cy)
                            val outerR = minOf(size.width, size.height) / 2f
                            val innerR = outerR * 0.52f
                            if (dist in innerR..outerR) {
                                var deg = Math.toDegrees(
                                    atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())
                                ).toFloat()
                                deg = (deg + 90f + 360f) % 360f
                                var acc = 0f
                                val hit = slices.indexOfFirst { slice ->
                                    val sweep = slice.percentage * 360f
                                    val inside = deg >= acc && deg <= acc + sweep
                                    acc += sweep
                                    inside
                                }
                                selectedIndex = if (hit == selectedIndex) -1 else hit
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (selectedIndex != -1) {
                                selectedIndex = -1
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }
            ) {
                val diameter = minOf(size.width, size.height)
                val baseStroke = diameter * 0.172f
                val activeStroke = diameter * 0.224f
                val inset = activeStroke / 2f + 5f
                val arcSize = Size(diameter - inset * 2, diameter - inset * 2)
                val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStroke)
                )

                val sweepProgress = sweepAnim.value.coerceIn(0f, 1f)
                var startAngle = -90f
                slices.forEachIndexed { index, slice ->
                    val rawSweep = slice.percentage * 360f * sweepProgress
                    val gap = if (slices.size > 1) 3.2f else 0f
                    val sweep = (rawSweep - gap).coerceAtLeast(0.6f)
                    val focus = sliceFocusProgress.getOrElse(index) { 0f }.coerceAtLeast(0f)
                    val animatedStroke = baseStroke + (activeStroke - baseStroke) * focus
                    val color = chartPalette[slice.colorIndex % chartPalette.size]
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = animatedStroke,
                            cap = StrokeCap.Butt
                        )
                    )
                    startAngle += rawSweep
                }
            }

            // 中心強調數據顯示（M3 Expressive AnimatedContent 物理縮放過場）
            AnimatedContent(
                targetState = highlighted?.let { selectedIndex to it },
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) +
                        scaleIn(motion.fastSpatialSpec(), initialScale = 0.92f)) togetherWith
                        fadeOut(motion.fastEffectsSpec())
                },
                label = "donut_center_readout"
            ) { current ->
                // 固定中心讀數區高度，避免點選分片切換顯示百分比時造成標題與金額上下位移
                Column(
                    modifier = Modifier.height(68.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = current?.second?.label ?: centerDefaultLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 44.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "NT$${numFmt.format(current?.second?.amount ?: totalAmount)}",
                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // 限制在圓環內側空洞寬度內，大字體時縮小字級避免壓到圓環
                        autoSize = TextAutoSize.StepBased(
                        minFontSize = 9.sp,
                        maxFontSize = MaterialTheme.typography.titleMediumEmphasized.fontSize
                    ),
                        modifier = Modifier.widthIn(max = 100.dp)
                    )
                    if (current != null) {
                        val subtitle = centerSubtitleProvider?.invoke(current.first, current.second)
                            ?: "${(current.second.percentage * 100f).roundToInt()}%"
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMediumEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 可點擊圖例明細（M3 Expressive Shape-Morphing 與 Tonal 色彩過渡）
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.forEachIndexed { idx, slice ->
                val color = chartPalette[slice.colorIndex % chartPalette.size]
                val isSelected = idx == selectedIndex
                val rowCorner by animateDpAsState(
                    targetValue = if (isSelected) 22.dp else 14.dp,
                    animationSpec = motion.fastSpatialSpec(),
                    label = "donut_legend_corner_$idx"
                )
                val rowContainer by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    animationSpec = motion.fastEffectsSpec(),
                    label = "donut_legend_bg_$idx"
                )
                val leadingIcon = legendLeadingIconProvider?.invoke(idx, slice)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(rowCorner))
                        .background(rowContainer)
                        // selectable 讓 TalkBack 讀出「已選取」狀態
                        .selectable(selected = isSelected, role = Role.RadioButton) {
                            selectedIndex = if (isSelected) -1 else idx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 12.dp else 10.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    if (leadingIcon != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(if (leadingIcon != null) 6.dp else 10.dp))
                    Text(
                        text = slice.label,
                        style = if (isSelected) {
                            MaterialTheme.typography.bodyMediumEmphasized
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "NT$${numFmt.format(slice.amount)}",
                        style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${(slice.percentage * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 46.dp)
                    )
                }
            }
        }
    }
}

/**
 * 共用 M3 Expressive 多月份趨勢柱狀圖（可選目標基準虛線與點擊切換月份）。
 *
 * 為什麼需要新增此共用元件（Why）：
 * 既有 [RemainingBalanceAreaChartCard] 表達的是隨期數遞減的剩餘金額面積曲線，
 * 無法清楚呈現「每月獨立金額對比安心額度／預算線」的離散分布。
 * 經確認必要性後抽入共用圖表模組 `FinancialCharts.kt`，供日常小帳與未來月度統計功能統一複用。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMonthlyBarChart(
    points: List<ExpressiveMonthlyBarPoint>,
    emptyHint: String,
    modifier: Modifier = Modifier,
    referenceLineAmount: Long? = null,
    referenceLineLabel: String? = null,
    canvasTag: String? = null,
    onSelectPoint: ((ExpressiveMonthlyBarPoint) -> Unit)? = null
) {
    val motion = MaterialTheme.motionScheme
    val reducedMotion = MaterialTheme.reducedMotion
    val barProgress = remember(points) { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(points, reducedMotion) {
        if (reducedMotion) {
            barProgress.snapTo(1f)
        } else {
            barProgress.snapTo(0f)
            barProgress.animateTo(1f, animationSpec = motion.slowSpatialSpec())
        }
    }

    val maxBarValue = remember(points, referenceLineAmount) {
        val maxSpend = points.maxOfOrNull { it.amount } ?: 0L
        maxOf(maxSpend, referenceLineAmount ?: 0L, 1_000L)
    }
    val hasAnySpend = remember(points) { points.any { it.amount > 0L } }

    if (!hasAnySpend) {
        Text(
            text = emptyHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            textAlign = TextAlign.Center
        )
        return
    }

    val selectedBarColor = MaterialTheme.colorScheme.primary
    val normalBarColor = MaterialTheme.colorScheme.secondaryContainer
    val overRefColor = MaterialTheme.colorScheme.error
    val refLineColor = MaterialTheme.semanticColors.almostDone
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (referenceLineAmount != null && referenceLineAmount > 0L && !referenceLineLabel.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 14.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(refLineColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = referenceLineLabel,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
                .then(if (canvasTag != null) Modifier.testTag(canvasTag) else Modifier)
        ) {
            val topPad = 14.dp.toPx()
            val bottomPad = 8.dp.toPx()
            val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val count = points.size.coerceAtLeast(1)
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.52f).coerceIn(14.dp.toPx(), 36.dp.toPx())
            val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())

            // 背景基準橫線（0%、50%、100%）
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = topPad + chartHeight * (1f - frac)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // 各月份圓角長條
            points.forEachIndexed { idx, point ->
                val ratio = (point.amount.toFloat() / maxBarValue.toFloat()).coerceIn(0f, 1f)
                val animatedHeight = (chartHeight * ratio * barProgress.value)
                    .coerceAtLeast(if (point.amount > 0L) 6.dp.toPx() else 0f)
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f
                val top = topPad + chartHeight - animatedHeight
                val isOverRef = referenceLineAmount != null && referenceLineAmount > 0L && point.amount >= referenceLineAmount
                val fill = when {
                    point.isSelected && isOverRef -> overRefColor
                    point.isSelected -> selectedBarColor
                    isOverRef -> overRefColor.copy(alpha = 0.55f)
                    else -> normalBarColor
                }
                if (animatedHeight > 0f) {
                    drawRoundRect(
                        color = fill,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, animatedHeight),
                        cornerRadius = corner
                    )
                }
            }

            // 目標基準虛線參考線
            if (referenceLineAmount != null && referenceLineAmount > 0L) {
                val refRatio = (referenceLineAmount.toFloat() / maxBarValue.toFloat()).coerceIn(0f, 1f)
                val refY = topPad + chartHeight * (1f - refRatio)
                drawLine(
                    color = refLineColor,
                    start = Offset(0f, refY),
                    end = Offset(size.width, refY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                )
            }
        }

        // X 軸月份標籤列（若提供回呼則可點擊切換月份）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { point ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = onSelectPoint != null, role = Role.Button) {
                            onSelectPoint?.invoke(point)
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = point.axisLabel,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        fontWeight = if (point.isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (point.isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                    Text(
                        text = compactNtShortLabel(point.amount),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = when {
                            point.amount < 0L -> MaterialTheme.semanticColors.paidOff
                            point.isSelected -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun compactNtShortLabel(amount: Long): String = when {
    amount == 0L -> "$0"
    amount < 0L -> {
        val absVal = -amount
        if (absVal >= 10_000L) String.format(Locale.US, "-$%.1fk", absVal / 1_000.0) else "-$$absVal"
    }
    amount >= 10_000L -> String.format(Locale.US, "$%.1fk", amount / 1_000.0)
    else -> "$$amount"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RemainingBalanceAreaChartCard(
    points: List<BalancePoint>,
    range: TimelineRange,
    onRangeChange: (TimelineRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = MaterialTheme.motionScheme
    val haptics = LocalHapticFeedback.current
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val defaultIdx = remember(points) {
        points.indexOfFirst { it.monthIndex == 0 }.takeIf { it >= 0 } ?: 0
    }
    var selectedIdx by remember(points, range) { mutableIntStateOf(defaultIdx) }
    val safeSelectedIdx = selectedIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = points.getOrNull(safeSelectedIdx)

    val reducedMotion = MaterialTheme.reducedMotion
    val hasAnyMilestone = remember(points) { points.any { it.milestoneItems.isNotEmpty() } }

    // M3 Expressive 物理彈簧：曲線進場與指示點平滑滑動跟隨
    val revealAnim = remember(points, range, reducedMotion) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(points, range, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.snapTo(0f)
            revealAnim.animateTo(1f, animationSpec = motion.slowSpatialSpec())
        }
    }

    val animatedSelectedPos by animateFloatAsState(
        targetValue = safeSelectedIdx.toFloat(),
        animationSpec = motion.defaultSpatialSpec(),
        label = "timeline_selected_pos"
    )

    // 僅在圖表上確有里程碑節點且未開啟減少動態時才啟動呼吸動畫，避免空轉 120fps 重繪
    val milestonePulse = if (hasAnyMilestone && !reducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "milestone_pulse")
        val pulse by pulseTransition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        )
        pulse
    } else {
        1f
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val milestoneColor = MaterialTheme.semanticColors.almostDone
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    ExpressiveCard(
        modifier = modifier,
        containerColor = surfaceColor
    ) {
        ExpressiveSectionHeader(
            icon = Icons.AutoMirrored.Filled.ShowChart,
            title = stringResource(R.string.chart_timeline_title),
            subtitle = stringResource(R.string.chart_timeline_subtitle),
            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
        )

        Spacer(modifier = Modifier.height(14.dp))

        // M3 Expressive Connected Button Group：12 個月 / 完整期程
        ExpressiveConnectedButtonGroup(
            items = TimelineRange.entries,
            selectedItem = range,
            onItemSelected = onRangeChange,
            labelProvider = { item ->
                stringResource(
                    if (item == TimelineRange.TWELVE_MONTHS) R.string.chart_range_12m
                    else R.string.chart_range_full
                )
            },
            tagProvider = { item ->
                if (item == TimelineRange.TWELVE_MONTHS) "timeline_12m_chip" else "timeline_full_chip"
            },
            equalWeights = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (points.size < 2) {
            Text(
                text = stringResource(R.string.bank_summary_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
            )
        } else {
            // 選中點位詳細資訊卡（M3 Expressive AnimatedContent 平滑切換數值）
            // 若任一月份含完繳里程碑，預留一致最小高度以防點選不同月份時下方折線圖 Canvas 上下跳動
            val hasAnyMilestone = remember(points) { points.any { it.milestoneItems.isNotEmpty() } }
            if (activePoint != null) {
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    AnimatedContent(
                        targetState = activePoint,
                        transitionSpec = {
                            (fadeIn(motion.fastEffectsSpec()) +
                                scaleIn(motion.fastSpatialSpec(), initialScale = 0.96f)) togetherWith
                                fadeOut(motion.fastEffectsSpec())
                        },
                        label = "timeline_detail_panel"
                    ) { point ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = if (hasAnyMilestone) 88.dp else 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExpressiveBadge(
                                        text = point.monthLabel,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textStyle = MaterialTheme.typography.labelMediumEmphasized.tabular(),
                                        horizontalPadding = 10.dp,
                                        verticalPadding = 3.dp
                                    )
                                    Text(
                                        text = stringResource(R.string.chart_monthly_due_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = "NT$${numFmt.format(point.monthlyPayment)}",
                                    style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.chart_remaining_balance,
                                    "NT$${numFmt.format(point.remainingBalance)}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (point.milestoneItems.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(
                                        R.string.chart_milestone_label,
                                        point.milestoneItems.joinToString("、")
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = milestoneColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val padH = 18.dp.toPx()
                            val usableW = (size.width - padH * 2).coerceAtLeast(1f)
                            val ratio = ((offset.x - padH) / usableW).coerceIn(0f, 1f)
                            val nearest = (ratio * (points.size - 1)).roundToInt()
                                .coerceIn(0, points.size - 1)
                            if (nearest != selectedIdx) {
                                selectedIdx = nearest
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }
            ) {
                val padH = 18.dp.toPx()
                val padTop = 14.dp.toPx()
                val padBottom = 18.dp.toPx()
                val chartW = (size.width - padH * 2).coerceAtLeast(1f)
                val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                val maxVal = (points.maxOf { it.monthlyPayment }.coerceAtLeast(1L).toFloat() * 1.12f)
                val revealProgress = revealAnim.value.coerceIn(0f, 1f)

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                for (g in 0..2) {
                    val y = padTop + chartH * (g / 2f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.6f),
                        start = Offset(padH, y),
                        end = Offset(size.width - padH, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                val coords = points.mapIndexed { idx, pt ->
                    val x = padH + chartW * (idx.toFloat() / (points.size - 1).toFloat())
                    val y = padTop + chartH * (1f - (pt.monthlyPayment.toFloat() / maxVal))
                    Offset(x, y)
                }

                val fullAreaPath = Path().apply {
                    moveTo(coords.first().x, padTop + chartH)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, padTop + chartH)
                    close()
                }
                val fullLinePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    coords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val revealClipRight = padH + chartW * revealProgress + 4.dp.toPx()
                val revealCount = (coords.size * revealProgress).toInt().coerceIn(1, coords.size)

                // 使用平滑 clipRect 掃繪取代逐點離散跳動，確保折線與面積進場絲滑流暢
                clipRect(right = revealClipRight) {
                    drawPath(
                        path = fullAreaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.30f * revealProgress.coerceAtLeast(0.25f)),
                                lineColor.copy(alpha = 0.02f)
                            ),
                            startY = padTop,
                            endY = padTop + chartH
                        )
                    )
                    drawPath(
                        path = fullLinePath,
                        color = lineColor,
                        style = Stroke(
                            width = 3.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                val todayIdx = points.indexOfFirst { it.monthIndex == 0 }
                if (todayIdx > 0 && todayIdx < coords.size) {
                    val todayX = coords[todayIdx].x
                    drawLine(
                        color = gridColor.copy(alpha = 0.85f),
                        start = Offset(todayX, padTop),
                        end = Offset(todayX, padTop + chartH),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                // 彈簧平滑插值之選中點座標（跨月份切換時自然滑動跟隨）
                val clampedPos = animatedSelectedPos.coerceIn(0f, coords.lastIndex.toFloat())
                val lowIdx = clampedPos.toInt().coerceIn(0, coords.lastIndex)
                val highIdx = (lowIdx + 1).coerceAtMost(coords.lastIndex)
                val frac = clampedPos - lowIdx
                val selPt = Offset(
                    x = coords[lowIdx].x + (coords[highIdx].x - coords[lowIdx].x) * frac,
                    y = coords[lowIdx].y + (coords[highIdx].y - coords[lowIdx].y) * frac
                )

                drawLine(
                    color = lineColor.copy(alpha = 0.45f * revealProgress),
                    start = Offset(selPt.x, padTop),
                    end = Offset(selPt.x, padTop + chartH),
                    strokeWidth = 1.5.dp.toPx()
                )

                points.forEachIndexed { idx, pt ->
                    if (idx >= revealCount) return@forEachIndexed
                    val c = coords[idx]
                    if (points.size <= 15 && idx != safeSelectedIdx && pt.milestoneItems.isEmpty()) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.55f),
                            radius = 2.8.dp.toPx(),
                            center = c
                        )
                    }
                    if (pt.milestoneItems.isNotEmpty()) {
                        drawCircle(
                            color = milestoneColor.copy(alpha = 0.28f),
                            radius = (9.5f * milestonePulse).dp.toPx(),
                            center = c
                        )
                        drawCircle(
                            color = milestoneColor,
                            radius = 5.dp.toPx(),
                            center = c
                        )
                    }
                }

                // 繪製彈簧跟隨中的選中指示圓點
                drawCircle(
                    color = surfaceColor,
                    radius = 7.8.dp.toPx(),
                    center = selPt
                )
                drawCircle(
                    color = lineColor,
                    radius = 5.2.dp.toPx(),
                    center = selPt
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = points.first().monthLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (points.size > 2) {
                    Text(
                        text = points[points.size / 2].monthLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = points.last().monthLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
