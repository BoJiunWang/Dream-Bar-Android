package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BalancePoint
import com.example.domain.model.DonutDimension
import com.example.domain.model.DonutSlice
import com.example.domain.model.TimelineRange
import com.example.ui.theme.ChartPalette
import com.example.ui.theme.StatusAlmostDoneLight
import com.example.ui.theme.monoNumericStyle
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 財務視覺化互動圖表元件（M3 Expressive 版本）
 * 套用模式：Composite Pattern + State Hoisting
 * 原生 API：Jetpack Compose Canvas、pointerInput (detectTapGestures)
 *
 * 為什麼這樣設計（Why）：
 * 採用 M3 Expressive 的 ExpressiveCard（Tonal Surface Container）與 Connected Button Group
 * 切換圖表維度與期程，配合圓潤端點、脈衝里程碑與等寬數字強調，讓財務趨勢清晰易讀。
 */
@Composable
fun InteractiveDonutChartCard(
    slices: List<DonutSlice>,
    selectedDimension: DonutDimension,
    onDimensionChange: (DonutDimension) -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var selectedIndex by remember(slices, selectedDimension) { mutableIntStateOf(-1) }
    val sweepAnim = remember(slices, selectedDimension) { Animatable(0f) }

    LaunchedEffect(slices, selectedDimension) {
        sweepAnim.snapTo(0f)
        sweepAnim.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
    }

    val totalAmount = remember(slices) { slices.sumOf { it.amount } }
    val highlighted = slices.getOrNull(selectedIndex)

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

        if (slices.isEmpty()) {
            Text(
                text = stringResource(R.string.bank_summary_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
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
                                } else {
                                    selectedIndex = -1
                                }
                            }
                        }
                ) {
                    val diameter = minOf(size.width, size.height)
                    val strokeWidth = diameter * 0.175f
                    val activeStroke = diameter * 0.22f
                    val inset = activeStroke / 2f + 4f
                    val arcSize = Size(diameter - inset * 2, diameter - inset * 2)
                    val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)

                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )

                    var startAngle = -90f
                    slices.forEachIndexed { index, slice ->
                        val rawSweep = slice.percentage * 360f * sweepAnim.value
                        val gap = if (slices.size > 1) 3.2f else 0f
                        val sweep = (rawSweep - gap).coerceAtLeast(0.6f)
                        val isSelected = index == selectedIndex
                        val color = ChartPalette[slice.colorIndex % ChartPalette.size]
                        drawArc(
                            color = color,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = if (isSelected) activeStroke else strokeWidth,
                                cap = StrokeCap.Butt
                            )
                        )
                        startAngle += rawSweep
                    }
                }

                // 中心強調數據顯示
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = highlighted?.label ?: stringResource(R.string.kpi_remaining_debt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 44.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "NT$${numFmt.format(highlighted?.amount ?: totalAmount)}",
                        style = monoNumericStyle(fontSizeSp = 16f, fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (highlighted != null) {
                        Text(
                            text = "${(highlighted.percentage * 100f).roundToInt()}%",
                            style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 可點擊圖例明細（Tonal 高亮膠囊）
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                slices.forEachIndexed { idx, slice ->
                    val color = ChartPalette[slice.colorIndex % ChartPalette.size]
                    val isSelected = idx == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .clickable { selectedIndex = if (isSelected) -1 else idx }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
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
                            style = monoNumericStyle(fontSizeSp = 13f, fontWeight = FontWeight.Bold),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${(slice.percentage * 100f).roundToInt()}%",
                            style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.SemiBold),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.width(36.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RemainingBalanceAreaChartCard(
    points: List<BalancePoint>,
    range: TimelineRange,
    onRangeChange: (TimelineRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var selectedIdx by remember(points, range) { mutableIntStateOf(0) }
    val safeSelectedIdx = selectedIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = points.getOrNull(safeSelectedIdx)

    val revealAnim = remember(points, range) { Animatable(0f) }
    LaunchedEffect(points, range) {
        revealAnim.snapTo(0f)
        revealAnim.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
    }

    val pulseTransition = rememberInfiniteTransition(label = "milestone_pulse")
    val milestonePulse by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val milestoneColor = StatusAlmostDoneLight
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    ExpressiveCard(
        modifier = modifier,
        containerColor = surfaceColor
    ) {
        ExpressiveSectionHeader(
            icon = Icons.Default.ShowChart,
            title = stringResource(R.string.chart_timeline_title),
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
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
            // 選中點位詳細資訊卡（Expressive Tonal Container）
            if (activePoint != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = activePoint.monthLabel,
                                    style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "NT$${numFmt.format(activePoint.remainingBalance)}",
                                style = monoNumericStyle(fontSizeSp = 17f, fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.chart_monthly_payment,
                                "NT$${numFmt.format(activePoint.monthlyPayment)}"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (activePoint.milestoneItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.chart_milestone_label,
                                    activePoint.milestoneItems.joinToString("、")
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
                            selectedIdx = nearest
                        }
                    }
            ) {
                val padH = 18.dp.toPx()
                val padTop = 14.dp.toPx()
                val padBottom = 18.dp.toPx()
                val chartW = (size.width - padH * 2).coerceAtLeast(1f)
                val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                val maxVal = points.maxOf { it.remainingBalance }.coerceAtLeast(1L).toFloat()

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
                    val y = padTop + chartH * (1f - (pt.remainingBalance.toFloat() / maxVal))
                    Offset(x, y)
                }

                val revealCount = (coords.size * revealAnim.value).toInt().coerceIn(2, coords.size)
                val visibleCoords = coords.take(revealCount)

                val areaPath = Path().apply {
                    moveTo(visibleCoords.first().x, padTop + chartH)
                    visibleCoords.forEach { lineTo(it.x, it.y) }
                    lineTo(visibleCoords.last().x, padTop + chartH)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.30f * revealAnim.value),
                            lineColor.copy(alpha = 0.02f)
                        ),
                        startY = padTop,
                        endY = padTop + chartH
                    )
                )

                val linePath = Path().apply {
                    moveTo(visibleCoords.first().x, visibleCoords.first().y)
                    visibleCoords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                val selPt = coords[safeSelectedIdx]
                drawLine(
                    color = lineColor.copy(alpha = 0.45f * revealAnim.value),
                    start = Offset(selPt.x, padTop),
                    end = Offset(selPt.x, padTop + chartH),
                    strokeWidth = 1.5.dp.toPx()
                )

                points.forEachIndexed { idx, pt ->
                    if (idx >= revealCount) return@forEachIndexed
                    val c = coords[idx]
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
                    if (idx == safeSelectedIdx) {
                        drawCircle(
                            color = surfaceColor,
                            radius = 7.5.dp.toPx(),
                            center = c
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 5.2.dp.toPx(),
                            center = c
                        )
                    }
                }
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
