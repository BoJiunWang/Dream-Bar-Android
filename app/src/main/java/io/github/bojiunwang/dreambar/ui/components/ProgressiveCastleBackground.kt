package io.github.bojiunwang.dreambar.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 檔案層級：UI / 隨築巢進度動態興建之夢想城堡背景畫布（ProgressiveCastleCanvas）
 * 套用模式：Declarative Procedural Canvas Artwork + Material 3 Dynamic Color Palette
 *
 * 為什麼這樣設計（Why）：
 * 以純 Compose Canvas 搭配 MaterialTheme.colorScheme 動態色票繪製，讓城堡建築隨房貸本金清償比例
 * 從 0%（建築藍圖虛線與地基）→ 20%（城牆與大門）→ 45%（左右雙塔）→ 70%（中央主堡與尖塔）
 * → 92%+（亮起暖黃窗光、旗幟飄揚與星光慶祝）絲滑生長，同時自動完美適配深淺色與 Material You 動態配色。
 */

/**
 * 依據清償比例（0f..1f）回傳對應的趣味築巢施工階段文案資源 ID。
 */
@StringRes
fun castleStageStringRes(progress: Float): Int {
    val pct = (progress.coerceIn(0f, 1f) * 100f)
    return when {
        pct >= 99.95f -> R.string.mortgage_castle_stage_6
        pct >= 92f -> R.string.mortgage_castle_stage_5
        pct >= 70f -> R.string.mortgage_castle_stage_4
        pct >= 45f -> R.string.mortgage_castle_stage_3
        pct >= 20f -> R.string.mortgage_castle_stage_2
        pct > 0.1f -> R.string.mortgage_castle_stage_1
        else -> R.string.mortgage_castle_stage_0
    }
}

/**
 * 城堡建造背景模式：
 * - [HERO_SCENIC]：用於主視覺卡內，右側／下方清晰呈現彩繪城堡與藍圖輪廓，左側柔和漸層保文字清晰。
 * - [PAGE_AMBIENT]：用於整個「築巢進度」分頁的最底層背景，柔和低透明度常駐，捲動清單時也能看見城堡慢慢長高。
 * - [CARD_WATERMARK]：用於單筆房貸卡片右下角，精巧呈現該筆房貸各自的城堡進度。
 * - [DASHBOARD_MINI]：用於總覽主視覺卡內嵌小舞台，乾淨精巧地呈現築巢城堡簡約進度。
 */
enum class CastleBackdropStyle {
    HERO_SCENIC,
    PAGE_AMBIENT,
    CARD_WATERMARK,
    DASHBOARD_MINI
}

@Composable
fun ProgressiveCastleCanvas(
    progress: Float,
    modifier: Modifier = Modifier,
    style: CastleBackdropStyle = CastleBackdropStyle.HERO_SCENIC
) {
    val clampedTarget = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing),
        label = "castle_build_progress"
    )

    // 旗幟微風飄動與完工星光閃爍動畫（純輕量相位，零配置開銷）
    val infiniteTransition = rememberInfiniteTransition(label = "castle_ambient_motion")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "castle_flag_wave"
    )
    val sparklePulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "castle_sparkle_pulse"
    )

    val colorScheme = MaterialTheme.colorScheme
    val paidOffColor = MaterialTheme.semanticColors.paidOff

    val alphaScale = when (style) {
        CastleBackdropStyle.HERO_SCENIC -> 1f
        CastleBackdropStyle.DASHBOARD_MINI -> 0.90f
        CastleBackdropStyle.PAGE_AMBIENT -> 0.46f
        CastleBackdropStyle.CARD_WATERMARK -> 0.34f
    }

    val skyGlowColor = colorScheme.tertiary.copy(alpha = 0.22f * alphaScale)
    val primaryGlowColor = colorScheme.primary.copy(alpha = 0.20f * alphaScale)
    val hillBackColor = colorScheme.primary.copy(alpha = 0.14f * alphaScale)
    val hillFrontColor = colorScheme.primary.copy(alpha = 0.22f * alphaScale)
    val blueprintColor = colorScheme.onPrimaryContainer.copy(alpha = 0.22f * alphaScale)
    val wallLightColor = colorScheme.primary.copy(alpha = 0.34f * alphaScale)
    val wallMidColor = colorScheme.primary.copy(alpha = 0.48f * alphaScale)
    val towerColor = colorScheme.secondary.copy(alpha = 0.46f * alphaScale)
    val keepColor = colorScheme.primary.copy(alpha = 0.56f * alphaScale)
    val roofColor = colorScheme.tertiary.copy(alpha = 0.62f * alphaScale)
    val gateColor = colorScheme.onPrimaryContainer.copy(alpha = 0.42f * alphaScale)
    val windowGlowColor = colorScheme.surfaceContainerLowest.copy(alpha = 0.88f * alphaScale)
    val flagColor = paidOffColor.copy(alpha = 0.82f * alphaScale)
    val cloudColor = colorScheme.surfaceContainerLowest.copy(alpha = 0.26f * alphaScale)

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        // 1. 夢幻天空柔光與遠近山丘
        if (style != CastleBackdropStyle.CARD_WATERMARK && style != CastleBackdropStyle.DASHBOARD_MINI) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryGlowColor, Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.18f),
                    radius = size.width * 0.52f
                ),
                radius = size.width * 0.52f,
                center = Offset(size.width * 0.82f, size.height * 0.18f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(skyGlowColor, Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.88f),
                    radius = size.width * 0.44f
                ),
                radius = size.width * 0.44f,
                center = Offset(size.width * 0.14f, size.height * 0.88f)
            )
        }

        // 計算城堡座標框（Hero 偏右下留白給左側數字；Ambient 置中沉底；Card 水印置右下）
        val castleBounds = when (style) {
            CastleBackdropStyle.HERO_SCENIC -> {
                val castleW = (size.width * 0.56f).coerceIn(130f, 440f)
                val castleH = (size.height * 0.78f).coerceAtMost(castleW * 0.92f)
                Rect(
                    left = size.width - castleW - size.width * 0.03f,
                    top = size.height - castleH - size.height * 0.05f,
                    right = size.width - size.width * 0.03f,
                    bottom = size.height - size.height * 0.05f
                )
            }
            CastleBackdropStyle.PAGE_AMBIENT -> {
                val castleW = (size.width * 0.82f).coerceIn(220f, 680f)
                val castleH = (castleW * 0.68f).coerceAtMost(size.height * 0.46f)
                val left = (size.width - castleW) / 2f
                Rect(
                    left = left,
                    top = size.height - castleH - size.height * 0.06f,
                    right = left + castleW,
                    bottom = size.height - size.height * 0.06f
                )
            }
            CastleBackdropStyle.CARD_WATERMARK -> {
                val castleW = (size.width * 0.34f).coerceIn(88f, 180f)
                val castleH = (castleW * 0.82f).coerceAtMost(size.height * 0.68f)
                Rect(
                    left = size.width - castleW - 12f,
                    top = size.height - castleH - 8f,
                    right = size.width - 12f,
                    bottom = size.height - 8f
                )
            }
            CastleBackdropStyle.DASHBOARD_MINI -> {
                val padX = size.width * 0.08f
                val padTop = size.height * 0.10f
                val padBottom = size.height * 0.06f
                val availW = (size.width - padX * 2f).coerceAtLeast(1f)
                val availH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                val castleW = availW.coerceAtMost(availH / 0.82f)
                val castleH = castleW * 0.82f
                val left = (size.width - castleW) / 2f
                Rect(
                    left = left,
                    top = size.height - padBottom - castleH,
                    right = left + castleW,
                    bottom = size.height - padBottom
                )
            }
        }

        // 2. 底部柔和草丘底座
        if (style != CastleBackdropStyle.CARD_WATERMARK && style != CastleBackdropStyle.DASHBOARD_MINI) {
            drawCastleHills(
                baseY = castleBounds.bottom,
                hillBackColor = hillBackColor,
                hillFrontColor = hillFrontColor
            )
        }

        // 3. 漂浮雲朵（隨進度漸明，營造童話天際感）
        if (style != CastleBackdropStyle.CARD_WATERMARK && style != CastleBackdropStyle.DASHBOARD_MINI) {
            drawSoftCloud(
                center = Offset(
                    castleBounds.left + castleBounds.width * 0.14f + sin(wavePhase * 0.5f) * 5f,
                    castleBounds.top + castleBounds.height * 0.16f
                ),
                scale = castleBounds.width * 0.075f,
                color = cloudColor
            )
            drawSoftCloud(
                center = Offset(
                    castleBounds.right - castleBounds.width * 0.12f - sin(wavePhase * 0.5f) * 4f,
                    castleBounds.top + castleBounds.height * 0.10f
                ),
                scale = castleBounds.width * 0.062f,
                color = cloudColor
            )
        }

        // 4. 完整城堡的虛線建築藍圖（即使 0% 也能預見夢想城堡輪廓）
        drawCastleBlueprintOutline(
            bounds = castleBounds,
            outlineColor = blueprintColor
        )

        // 5. 依清償比例由下而上逐層建造實體城堡（分段彈性成長 + 整體水位裁切）
        if (animatedProgress > 0.002f) {
            val builtVisualRatio = (0.08f + animatedProgress * 0.92f).coerceIn(0f, 1f)
            val revealTop = castleBounds.bottom - castleBounds.height * builtVisualRatio

            clipRect(
                left = castleBounds.left - castleBounds.width * 0.1f,
                top = revealTop,
                right = castleBounds.right + castleBounds.width * 0.1f,
                bottom = castleBounds.bottom + 8f
            ) {
                drawSolidCastle(
                    bounds = castleBounds,
                    progress = animatedProgress,
                    wallLightColor = wallLightColor,
                    wallMidColor = wallMidColor,
                    towerColor = towerColor,
                    keepColor = keepColor,
                    roofColor = roofColor,
                    gateColor = gateColor,
                    windowGlowColor = windowGlowColor,
                    sparklePulse = sparklePulse
                )
            }

            // 正在施工中的水平發光進度基準線（未滿 100% 時顯示淡淡的築磚光線）
            if (animatedProgress < 0.995f && style != CastleBackdropStyle.CARD_WATERMARK) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, flagColor, Color.Transparent),
                        startX = castleBounds.left,
                        endX = castleBounds.right
                    ),
                    start = Offset(castleBounds.left, revealTop),
                    end = Offset(castleBounds.right, revealTop),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
        }

        // 6. 高進度（≥ 82%）升起三面隨風飄揚的皇家旗幟；接近完工（≥ 95%）綻放星光慶祝
        if (animatedProgress >= 0.82f) {
            val flagAlpha = ((animatedProgress - 0.82f) / 0.15f).coerceIn(0f, 1f)
            drawCastleFlags(
                bounds = castleBounds,
                wavePhase = wavePhase,
                poleColor = gateColor.copy(alpha = gateColor.alpha * flagAlpha),
                flagColor = flagColor.copy(alpha = flagColor.alpha * flagAlpha)
            )
        }

        if (animatedProgress >= 0.95f && style != CastleBackdropStyle.CARD_WATERMARK) {
            val starAlpha = ((animatedProgress - 0.95f) / 0.05f).coerceIn(0f, 1f) * sparklePulse
            drawCelebrationSparkles(
                bounds = castleBounds,
                color = windowGlowColor.copy(alpha = (windowGlowColor.alpha * 1.15f).coerceAtMost(0.95f) * starAlpha)
            )
        }
    }
}

private fun DrawScope.drawCastleHills(
    baseY: Float,
    hillBackColor: Color,
    hillFrontColor: Color
) {
    val backHill = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, baseY - size.height * 0.02f)
        cubicTo(
            size.width * 0.25f, baseY - size.height * 0.11f,
            size.width * 0.55f, baseY + size.height * 0.02f,
            size.width, baseY - size.height * 0.07f
        )
        lineTo(size.width, size.height)
        close()
    }
    drawPath(backHill, color = hillBackColor)

    val frontHill = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, baseY + size.height * 0.03f)
        cubicTo(
            size.width * 0.35f, baseY - size.height * 0.05f,
            size.width * 0.70f, baseY - size.height * 0.08f,
            size.width, baseY + size.height * 0.01f
        )
        lineTo(size.width, size.height)
        close()
    }
    drawPath(frontHill, color = hillFrontColor)
}

private fun DrawScope.drawSoftCloud(
    center: Offset,
    scale: Float,
    color: Color
) {
    drawCircle(color = color, radius = scale * 0.85f, center = Offset(center.x - scale * 0.75f, center.y + scale * 0.12f))
    drawCircle(color = color, radius = scale * 1.1f, center = center)
    drawCircle(color = color, radius = scale * 0.78f, center = Offset(center.x + scale * 0.85f, center.y + scale * 0.16f))
}

private fun DrawScope.drawCastleBlueprintOutline(
    bounds: Rect,
    outlineColor: Color
) {
    val w = bounds.width
    val h = bounds.height
    val l = bounds.left
    val b = bounds.bottom
    val dash = Stroke(
        width = 2.2f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
    )

    // 整體城堡建築輪廓路徑（左右衛塔 + 城牆 + 中央主堡尖塔）
    val silhouette = Path().apply {
        // 地基左端
        moveTo(l + w * 0.06f, b)
        // 左衛塔外牆
        lineTo(l + w * 0.06f, b - h * 0.56f)
        // 左塔屋頂
        lineTo(l + w * 0.15f, b - h * 0.78f)
        lineTo(l + w * 0.24f, b - h * 0.56f)
        // 左側城牆頂
        lineTo(l + w * 0.24f, b - h * 0.44f)
        lineTo(l + w * 0.34f, b - h * 0.44f)
        // 中央主堡外牆
        lineTo(l + w * 0.34f, b - h * 0.72f)
        // 中央尖塔屋頂
        lineTo(l + w * 0.50f, b - h * 0.96f)
        lineTo(l + w * 0.66f, b - h * 0.72f)
        // 右側城牆頂
        lineTo(l + w * 0.66f, b - h * 0.44f)
        lineTo(l + w * 0.76f, b - h * 0.44f)
        // 右衛塔屋頂
        lineTo(l + w * 0.76f, b - h * 0.56f)
        lineTo(l + w * 0.85f, b - h * 0.78f)
        lineTo(l + w * 0.94f, b - h * 0.56f)
        // 右衛塔外牆到底
        lineTo(l + w * 0.94f, b)
        close()
    }
    drawPath(silhouette, color = outlineColor, style = dash)
}

private fun DrawScope.drawSolidCastle(
    bounds: Rect,
    progress: Float,
    wallLightColor: Color,
    wallMidColor: Color,
    towerColor: Color,
    keepColor: Color,
    roofColor: Color,
    gateColor: Color,
    windowGlowColor: Color,
    sparklePulse: Float
) {
    val w = bounds.width
    val h = bounds.height
    val l = bounds.left
    val b = bounds.bottom

    // 1. 地基石台 (Foundation)
    drawRoundRect(
        color = wallMidColor,
        topLeft = Offset(l + w * 0.03f, b - h * 0.10f),
        size = Size(w * 0.94f, h * 0.10f),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // 2. 中央主堡本體 (Grand Central Keep)
    val keepLeft = l + w * 0.34f
    val keepWidth = w * 0.32f
    val keepTop = b - h * 0.72f
    drawRect(
        color = keepColor,
        topLeft = Offset(keepLeft, keepTop),
        size = Size(keepWidth, h * 0.62f)
    )

    // 中央主堡城垛 (Battlements)
    val keepMerlonCount = 5
    val keepMerlonW = keepWidth / (keepMerlonCount * 2 - 1)
    for (i in 0 until keepMerlonCount) {
        drawRect(
            color = keepColor,
            topLeft = Offset(keepLeft + i * keepMerlonW * 2f, keepTop - h * 0.045f),
            size = Size(keepMerlonW, h * 0.045f)
        )
    }

    // 中央尖塔屋頂 (Central Spire Roof)
    val centerRoof = Path().apply {
        moveTo(keepLeft - w * 0.025f, keepTop)
        lineTo(l + w * 0.50f, b - h * 0.96f)
        lineTo(keepLeft + keepWidth + w * 0.025f, keepTop)
        close()
    }
    drawPath(centerRoof, color = roofColor)

    // 3. 左右雙衛塔 (Left & Right Watchtowers)
    val towerW = w * 0.18f
    val towerH = h * 0.48f
    val towerTop = b - h * 0.56f
    val leftTowerX = l + w * 0.06f
    val rightTowerX = l + w * 0.76f

    listOf(leftTowerX, rightTowerX).forEach { tx ->
        drawRect(
            color = towerColor,
            topLeft = Offset(tx, towerTop),
            size = Size(towerW, towerH)
        )
        // 衛塔尖頂
        val turretRoof = Path().apply {
            moveTo(tx - w * 0.02f, towerTop)
            lineTo(tx + towerW / 2f, b - h * 0.78f)
            lineTo(tx + towerW + w * 0.02f, towerTop)
            close()
        }
        drawPath(turretRoof, color = roofColor)
    }

    // 4. 外城牆 (Curtain Wall)
    val wallLeft = l + w * 0.22f
    val wallWidth = w * 0.56f
    val wallTop = b - h * 0.44f
    drawRect(
        color = wallLightColor,
        topLeft = Offset(wallLeft, wallTop),
        size = Size(wallWidth, h * 0.34f)
    )

    // 城牆頂部城垛 (Wall Battlements)
    val wallMerlonCount = 7
    val wallMerlonW = wallWidth / (wallMerlonCount * 2 - 1)
    for (i in 0 until wallMerlonCount) {
        drawRect(
            color = wallLightColor,
            topLeft = Offset(wallLeft + i * wallMerlonW * 2f, wallTop - h * 0.04f),
            size = Size(wallMerlonW, h * 0.04f)
        )
    }

    // 城牆磚紋（增加一磚一瓦的築巢質感）
    val mortarColor = gateColor.copy(alpha = gateColor.alpha * 0.28f)
    val brickRows = 4
    val wallBodyH = h * 0.34f
    for (r in 1 until brickRows) {
        val rowY = wallTop + wallBodyH * (r.toFloat() / brickRows)
        drawLine(
            color = mortarColor,
            start = Offset(wallLeft + 4f, rowY),
            end = Offset(wallLeft + wallWidth - 4f, rowY),
            strokeWidth = 1.2f
        )
    }

    // 5. 拱形城堡大門 (Arched Main Gate)
    val gateW = w * 0.16f
    val gateH = h * 0.24f
    val gateLeft = l + w * 0.50f - gateW / 2f
    val gateRectTop = b - gateH
    val gatePath = Path().apply {
        moveTo(gateLeft, b)
        lineTo(gateLeft, gateRectTop + gateW / 2f)
        arcTo(
            rect = Rect(gateLeft, gateRectTop, gateLeft + gateW, gateRectTop + gateW),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        lineTo(gateLeft + gateW, b)
        close()
    }
    drawPath(gatePath, color = gateColor)

    // 6. 拱形暖光窗戶（進度越高越明亮，完工微微呼吸閃爍）
    val glowBoost = if (progress >= 0.90f) 0.78f + 0.22f * sparklePulse else 0.75f
    val winColor = windowGlowColor.copy(alpha = (windowGlowColor.alpha * glowBoost).coerceIn(0f, 1f))

    // 中央主堡窗（上圓窗 + 雙拱窗）
    drawCircle(
        color = winColor,
        radius = w * 0.036f,
        center = Offset(l + w * 0.50f, keepTop + h * 0.09f)
    )
    drawArchedWindow(
        centerX = l + w * 0.43f,
        topY = keepTop + h * 0.16f,
        width = w * 0.055f,
        height = h * 0.10f,
        color = winColor
    )
    drawArchedWindow(
        centerX = l + w * 0.57f,
        topY = keepTop + h * 0.16f,
        width = w * 0.055f,
        height = h * 0.10f,
        color = winColor
    )

    // 左右雙塔窗戶
    drawArchedWindow(
        centerX = leftTowerX + towerW / 2f,
        topY = towerTop + h * 0.10f,
        width = w * 0.052f,
        height = h * 0.11f,
        color = winColor
    )
    drawArchedWindow(
        centerX = rightTowerX + towerW / 2f,
        topY = towerTop + h * 0.10f,
        width = w * 0.052f,
        height = h * 0.11f,
        color = winColor
    )

    // 外城牆兩側小窗
    drawArchedWindow(
        centerX = l + w * 0.31f,
        topY = wallTop + h * 0.10f,
        width = w * 0.044f,
        height = h * 0.085f,
        color = winColor
    )
    drawArchedWindow(
        centerX = l + w * 0.69f,
        topY = wallTop + h * 0.10f,
        width = w * 0.044f,
        height = h * 0.085f,
        color = winColor
    )
}

private fun DrawScope.drawArchedWindow(
    centerX: Float,
    topY: Float,
    width: Float,
    height: Float,
    color: Color
) {
    val left = centerX - width / 2f
    val path = Path().apply {
        moveTo(left, topY + height)
        lineTo(left, topY + width / 2f)
        arcTo(
            rect = Rect(left, topY, left + width, topY + width),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        lineTo(left + width, topY + height)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawCastleFlags(
    bounds: Rect,
    wavePhase: Float,
    poleColor: Color,
    flagColor: Color
) {
    val w = bounds.width
    val h = bounds.height
    val l = bounds.left
    val b = bounds.bottom

    val peaks = listOf(
        Triple(l + w * 0.50f, b - h * 0.96f, 1.0f),
        Triple(l + w * 0.15f, b - h * 0.78f, 0.78f),
        Triple(l + w * 0.85f, b - h * 0.78f, 0.78f)
    )

    peaks.forEachIndexed { idx, (px, py, scale) ->
        val poleH = h * 0.11f * scale
        val flagLen = w * 0.095f * scale
        val flagH = h * 0.055f * scale
        val flutter = sin(wavePhase + idx * 1.4f) * (flagH * 0.35f)

        drawLine(
            color = poleColor,
            start = Offset(px, py + 2f),
            end = Offset(px, py - poleH),
            strokeWidth = 2.4f * scale,
            cap = StrokeCap.Round
        )

        val pennant = Path().apply {
            moveTo(px, py - poleH)
            quadraticTo(
                px + flagLen * 0.55f,
                py - poleH - flutter,
                px + flagLen,
                py - poleH + flagH * 0.45f + flutter * 0.6f
            )
            lineTo(px, py - poleH + flagH)
            close()
        }
        drawPath(pennant, color = flagColor)
    }
}

private fun DrawScope.drawCelebrationSparkles(
    bounds: Rect,
    color: Color
) {
    val w = bounds.width
    val h = bounds.height
    val l = bounds.left
    val b = bounds.bottom

    val stars = listOf(
        Triple(l + w * 0.32f, b - h * 0.90f, w * 0.032f),
        Triple(l + w * 0.68f, b - h * 0.92f, w * 0.028f),
        Triple(l + w * 0.50f, b - h * 1.06f, w * 0.036f),
        Triple(l + w * 0.08f, b - h * 0.84f, w * 0.024f),
        Triple(l + w * 0.92f, b - h * 0.84f, w * 0.024f)
    )

    stars.forEach { (sx, sy, radius) ->
        val starPath = Path().apply {
            for (i in 0 until 8) {
                val r = if (i % 2 == 0) radius else radius * 0.34f
                val angle = (i * PI / 4.0)
                val x = sx + (cos(angle) * r).toFloat()
                val y = sy + (sin(angle) * r).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(starPath, color = color)
    }
}
