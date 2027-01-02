package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.bojiunwang.dreambar.ui.theme.LocalIsDarkTheme
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 檔案層級：UI / 童話城堡風動態圓夢小精靈繪製元件（DreamSpriteMascot）
 * 套用模式：Procedural Vector Canvas Animation + Dynamic Material You Palette
 *
 * 為什麼這樣設計（Why）：
 * 以童話繪本感打造「城堡守護小精靈」——軟萌棉花糖精靈身形、雙瓣透光蝴蝶仙子翼、
 * 頭頂斜戴迷你童話城堡尖塔小冠與隨風飄揚的小旗幟、水汪汪雙層星光大眼與粉嫩腮紅，
 * 徹底告別冰冷機器人感；所有主色與披風色動態取自 `MaterialTheme.colorScheme`，
 * 並以彈性呼吸（Squash & Stretch）、自然眨眼、拍翅與飄旗展現生命力。
 */
@Composable
fun DreamSpriteMascot(
    mood: SpriteMood,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    isStartled: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    val isLightSurface = !LocalIsDarkTheme.current
    val reducedMotion = MaterialTheme.reducedMotion

    // 柔和繪本調色盤：保留動態主題色靈魂，但始終維持溫暖粉嫩可愛感
    val creamyBodyTop = if (isLightSurface) {
        lerp(Color(0xFFFFFDF8), scheme.primaryContainer, 0.18f)
    } else {
        lerp(Color(0xFFFFF6EB), scheme.primaryContainer, 0.28f)
    }
    val creamyBodyBottom = if (isLightSurface) {
        lerp(Color(0xFFFFF1E6), scheme.primaryContainer, 0.42f)
    } else {
        lerp(Color(0xFFEAD9D5), scheme.primaryContainer, 0.45f)
    }
    val bodyOutline = lerp(scheme.primary, Color(0xFF6B4E5E), 0.45f).copy(alpha = 0.45f)

    // 童話城堡披風與迷你城堡小冠
    val castleWallColor = lerp(scheme.primaryContainer, Color(0xFFFFF4E6), 0.35f)
    val castleRoofColor = when (mood) {
        SpriteMood.HAPPY -> lerp(scheme.tertiary, scheme.primary, 0.35f)
        SpriteMood.THINKING -> scheme.primary
        SpriteMood.GENTLE_CARE -> lerp(scheme.secondary, Color(0xFFE5989B), 0.35f)
        SpriteMood.IDLE -> scheme.primary
    }
    val capeColor = lerp(scheme.primary, scheme.tertiary, 0.25f)
    val capeTrimGold = lerp(Color(0xFFFFD97D), scheme.tertiaryContainer, 0.25f)
    val pennantFlagColor = lerp(Color(0xFFFF7D97), scheme.tertiary, 0.4f)

    // 透光雙瓣仙子翼
    val wingUpper = lerp(scheme.tertiaryContainer, Color(0xFFFFFFFF), 0.35f)
    val wingLower = lerp(scheme.primaryContainer, Color(0xFFFFF0F6), 0.45f)
    val wingEdge = scheme.primary.copy(alpha = 0.42f)

    // 暖萌五官色（暖深可可紫，避免生硬純黑或電子螢光感）
    val eyeInk = Color(0xFF3A2838)
    val blushColor = Color(0xFFFF8FA3)
    val sparkleGold = Color(0xFFFFDC73)

    val breathPhase: Float
    val wingPhase: Float
    val flagWave: Float
    val eyeOpenness: Float
    val orbitAngle: Float
    if (reducedMotion) {
        // 減少動態模式：停用 5 組無限迴圈動畫以節電並遵守系統無障礙偏好
        breathPhase = 0.5f
        wingPhase = 0f
        flagWave = 0f
        eyeOpenness = 1f
        orbitAngle = 0f
    } else {
        val infinite = rememberInfiniteTransition(label = "castle_sprite_life")

        // 1. 軟萌彈性呼吸（浮動 + 微幅 Q 彈起伏）
        val animBreath by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (mood == SpriteMood.THINKING) 1150 else 2300,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sprite_breath"
        )
        breathPhase = animBreath

        // 2. 雙瓣仙子翼輕拍
        val animWing by infinite.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (mood) {
                        SpriteMood.THINKING -> 280
                        SpriteMood.HAPPY -> 340
                        else -> 680
                    },
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sprite_wings"
        )
        wingPhase = animWing

        // 3. 城堡小旗幟迎風飄動
        val animFlag by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "castle_flag_wave"
        )
        flagWave = animFlag

        // 4. 自然俏皮眨眼（偶爾連眨兩下超可愛！）
        val animEye by infinite.animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 4800
                    1f at 0
                    1f at 3600
                    0.06f at 3710
                    1f at 3830
                    1f at 4050
                    0.08f at 4140
                    1f at 4260
                    1f at 4800
                },
                repeatMode = RepeatMode.Restart
            ),
            label = "sprite_blink"
        )
        eyeOpenness = animEye

        // 5. 星塵魔法粒子緩慢公轉
        val animOrbit by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (mood == SpriteMood.THINKING) 2000 else 6500,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "sprite_sparkles"
        )
        orbitAngle = animOrbit
    }

    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension
        val cx = this.size.width / 2f
        val bobY = (0.5f - breathPhase) * unit * 0.055f
        val cy = this.size.height * 0.56f + bobY

        // 0. 柔和魔法光暈底盤（讓精靈像從童話城堡飛出來一樣輕盈）
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    wingUpper.copy(alpha = if (mood == SpriteMood.THINKING) 0.60f else 0.36f),
                    castleRoofColor.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = unit * 0.50f
            ),
            radius = unit * 0.50f,
            center = Offset(cx, cy)
        )

        // 1. 雙瓣透光童話仙子翼（驚嚇時翅膀猛然張大，拍得更快更有驚嚇感）
        val wingFlapDeg = if (isStartled) {
            22f + wingPhase * 10f
        } else {
            wingPhase * if (mood == SpriteMood.THINKING) 18f else 12f
        }
        drawFairytaleWings(
            cx = cx,
            cy = cy + unit * 0.02f,
            unit = unit,
            flapDeg = wingFlapDeg,
            upperColor = wingUpper,
            lowerColor = wingLower,
            edgeColor = wingEdge
        )

        // 2. 軟萌棉花糖小精靈身體（微 Q 彈 Squash & Stretch，驚嚇時瞬間往上拉長彈起）
        val squashX = if (isStartled) 0.93f else 1f + (breathPhase - 0.5f) * 0.045f
        val squashY = if (isStartled) 1.08f else 1f - (breathPhase - 0.5f) * 0.045f
        scale(scaleX = squashX, scaleY = squashY, pivot = Offset(cx, cy + unit * 0.06f)) {
            val bodyPath = Path().apply {
                val topY = cy - unit * 0.25f
                val bottomY = cy + unit * 0.29f
                val halfW = unit * 0.28f
                moveTo(cx, topY)
                // 右半圓滾臉頰與小肚肚
                cubicTo(
                    cx + halfW * 0.88f, topY,
                    cx + halfW * 1.06f, cy - unit * 0.04f,
                    cx + halfW * 0.94f, cy + unit * 0.14f
                )
                cubicTo(
                    cx + halfW * 0.84f, bottomY,
                    cx + halfW * 0.36f, bottomY + unit * 0.02f,
                    cx, bottomY
                )
                // 左半對稱
                cubicTo(
                    cx - halfW * 0.36f, bottomY + unit * 0.02f,
                    cx - halfW * 0.84f, bottomY,
                    cx - halfW * 0.94f, cy + unit * 0.14f
                )
                cubicTo(
                    cx - halfW * 1.06f, cy - unit * 0.04f,
                    cx - halfW * 0.88f, topY,
                    cx, topY
                )
                close()
            }

            drawPath(
                path = bodyPath,
                brush = Brush.verticalGradient(
                    colors = listOf(creamyBodyTop, creamyBodyBottom),
                    startY = cy - unit * 0.26f,
                    endY = cy + unit * 0.30f
                )
            )

            // 3. 童話城堡波浪小披風（披在圓滾滾下身，點綴金色小鑽石領扣）
            drawCastleCape(
                cx = cx,
                cy = cy,
                unit = unit,
                capeColor = capeColor,
                trimGold = capeTrimGold
            )

            // 柔和繪本外框描邊（讓角色更立體又柔軟）
            drawPath(
                path = bodyPath,
                color = bodyOutline,
                style = Stroke(width = unit * 0.018f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 額頭暖光小反光
            drawOval(
                color = Color.White.copy(alpha = 0.55f),
                topLeft = Offset(cx - unit * 0.14f, cy - unit * 0.21f),
                size = Size(unit * 0.13f, unit * 0.055f)
            )

            // 4. 迷你童話城堡尖塔小冠（驚嚇時小冠會彈飛起並往旁歪斜！）
            drawMiniCastleCrown(
                cx = cx + unit * 0.02f,
                headTopY = cy - unit * (if (isStartled) 0.285f else 0.23f),
                unit = unit,
                wallColor = castleWallColor,
                roofColor = castleRoofColor,
                goldTrim = capeTrimGold,
                flagColor = pennantFlagColor,
                outlineColor = bodyOutline,
                flagWave = flagWave,
                extraTiltDeg = if (isStartled) -12f else 0f
            )

            // 5. 超可愛萌萌五官（驚嚇 O_O 大眼與小 O 嘴 / 水汪汪雙星光大眼 + 粉嫩腮紅 + 貓咪小嘴）
            drawKawaiiFace(
                cx = cx,
                cy = cy - unit * 0.02f,
                unit = unit,
                mood = mood,
                isStartled = isStartled,
                eyeOpenness = eyeOpenness,
                eyeInk = eyeInk,
                blushColor = blushColor
            )

            // 6. 軟萌短短小精靈手手（驚嚇時雙手慌張舉高張開）
            val pawLift = when {
                isStartled -> -unit * 0.145f
                mood == SpriteMood.HAPPY -> -unit * 0.05f - breathPhase * unit * 0.02f
                mood == SpriteMood.THINKING -> -unit * 0.025f
                else -> 0f
            }
            val pawSpreadX = if (isStartled) unit * 0.285f else unit * 0.245f
            val pawR = unit * 0.055f
            listOf(-1f, 1f).forEach { dir ->
                val pawCenter = Offset(
                    cx + dir * pawSpreadX,
                    cy + unit * 0.105f + pawLift
                )
                drawCircle(
                    color = creamyBodyTop,
                    radius = pawR,
                    center = pawCenter
                )
                drawCircle(
                    color = bodyOutline,
                    radius = pawR,
                    center = pawCenter,
                    style = Stroke(width = unit * 0.015f)
                )
            }
        }

        // 7. 環繞漂浮的童話星光魔塵（驚嚇時改為亮眼卡通驚嘆號「!」＋放射驚嚇線＋藍色小冷汗 💧）
        if (isStartled) {
            drawStartledShockBurst(
                cx = cx,
                cy = cy,
                unit = unit,
                accentColor = pennantFlagColor,
                sparkleGold = sparkleGold
            )
        } else {
            val sparkleCount = if (mood == SpriteMood.THINKING) 4 else 2
            val orbitR = unit * 0.43f
            for (i in 0 until sparkleCount) {
                val deg = orbitAngle + i * (360f / sparkleCount)
                val rad = deg * PI / 180.0
                val sx = cx + (cos(rad) * orbitR).toFloat()
                val sy = (cy - unit * 0.04f) + (sin(rad) * orbitR * 0.72f).toFloat()
                val starR = unit * if (i % 2 == 0) 0.044f else 0.030f
                drawFourPointStar(
                    center = Offset(sx, sy),
                    radius = starR,
                    color = if (i % 2 == 0) sparkleGold else wingUpper
                )
            }
        }
    }
}

private fun DrawScope.drawFairytaleWings(
    cx: Float,
    cy: Float,
    unit: Float,
    flapDeg: Float,
    upperColor: Color,
    lowerColor: Color,
    edgeColor: Color
) {
    listOf(-1f, 1f).forEach { dir ->
        val pivot = Offset(cx + dir * unit * 0.21f, cy + unit * 0.01f)
        rotate(degrees = dir * flapDeg, pivot = pivot) {
            // 上翼大花瓣
            val upperWing = Path().apply {
                moveTo(pivot.x, pivot.y)
                cubicTo(
                    pivot.x + dir * unit * 0.14f, pivot.y - unit * 0.22f,
                    pivot.x + dir * unit * 0.30f, pivot.y - unit * 0.14f,
                    pivot.x + dir * unit * 0.25f, pivot.y + unit * 0.01f
                )
                cubicTo(
                    pivot.x + dir * unit * 0.20f, pivot.y + unit * 0.09f,
                    pivot.x + dir * unit * 0.08f, pivot.y + unit * 0.06f,
                    pivot.x, pivot.y + unit * 0.03f
                )
                close()
            }
            drawPath(
                path = upperWing,
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.85f), upperColor.copy(alpha = 0.72f)),
                    center = Offset(pivot.x + dir * unit * 0.14f, pivot.y - unit * 0.05f),
                    radius = unit * 0.24f
                )
            )
            drawPath(
                path = upperWing,
                color = edgeColor,
                style = Stroke(width = unit * 0.014f, join = StrokeJoin.Round)
            )

            // 下翼小花瓣
            val lowerWing = Path().apply {
                moveTo(pivot.x, pivot.y + unit * 0.03f)
                cubicTo(
                    pivot.x + dir * unit * 0.16f, pivot.y + unit * 0.04f,
                    pivot.x + dir * unit * 0.22f, pivot.y + unit * 0.16f,
                    pivot.x + dir * unit * 0.11f, pivot.y + unit * 0.20f
                )
                cubicTo(
                    pivot.x + dir * unit * 0.04f, pivot.y + unit * 0.21f,
                    pivot.x + dir * unit * 0.01f, pivot.y + unit * 0.12f,
                    pivot.x, pivot.y + unit * 0.05f
                )
                close()
            }
            drawPath(
                path = lowerWing,
                color = lowerColor.copy(alpha = 0.76f)
            )
            drawPath(
                path = lowerWing,
                color = edgeColor,
                style = Stroke(width = unit * 0.012f, join = StrokeJoin.Round)
            )
        }
    }
}

private fun DrawScope.drawCastleCape(
    cx: Float,
    cy: Float,
    unit: Float,
    capeColor: Color,
    trimGold: Color
) {
    val neckY = cy + unit * 0.10f
    val bottomY = cy + unit * 0.295f
    val halfW = unit * 0.255f

    // 柔軟皇室小披風
    val capePath = Path().apply {
        moveTo(cx - unit * 0.18f, neckY)
        quadraticTo(cx, neckY + unit * 0.055f, cx + unit * 0.18f, neckY)
        cubicTo(
            cx + halfW * 1.04f, neckY + unit * 0.07f,
            cx + halfW * 0.94f, bottomY - unit * 0.01f,
            cx + halfW * 0.56f, bottomY
        )
        // 波浪裙擺
        quadraticTo(cx + halfW * 0.28f, bottomY + unit * 0.028f, cx, bottomY + unit * 0.004f)
        quadraticTo(cx - halfW * 0.28f, bottomY + unit * 0.028f, cx - halfW * 0.56f, bottomY)
        cubicTo(
            cx - halfW * 0.94f, bottomY - unit * 0.01f,
            cx - halfW * 1.04f, neckY + unit * 0.07f,
            cx - unit * 0.18f, neckY
        )
        close()
    }
    drawPath(
        path = capePath,
        brush = Brush.verticalGradient(
            colors = listOf(capeColor.copy(alpha = 0.92f), capeColor.copy(alpha = 0.74f)),
            startY = neckY,
            endY = bottomY + unit * 0.03f
        )
    )

    // 金色領口波浪滾邊
    val collarPath = Path().apply {
        moveTo(cx - unit * 0.165f, neckY + unit * 0.005f)
        quadraticTo(cx, neckY + unit * 0.068f, cx + unit * 0.165f, neckY + unit * 0.005f)
    }
    drawPath(
        path = collarPath,
        color = trimGold,
        style = Stroke(width = unit * 0.024f, cap = StrokeCap.Round)
    )

    // 領口金色小菱形徽章扣
    val gemY = neckY + unit * 0.044f
    val gemR = unit * 0.032f
    val gemPath = Path().apply {
        moveTo(cx, gemY - gemR)
        lineTo(cx + gemR * 0.82f, gemY)
        lineTo(cx, gemY + gemR)
        lineTo(cx - gemR * 0.82f, gemY)
        close()
    }
    drawPath(path = gemPath, color = trimGold)
}

private fun DrawScope.drawMiniCastleCrown(
    cx: Float,
    headTopY: Float,
    unit: Float,
    wallColor: Color,
    roofColor: Color,
    goldTrim: Color,
    flagColor: Color,
    outlineColor: Color,
    flagWave: Float,
    extraTiltDeg: Float = 0f
) {
    // 俏皮微傾 7 度戴在頭頂的童話城堡小尖塔冠（驚嚇時額外彈起歪斜）
    rotate(degrees = 7f + extraTiltDeg, pivot = Offset(cx, headTopY)) {
        val towerW = unit * 0.24f
        val towerH = unit * 0.12f
        val towerLeft = cx - towerW / 2f
        val towerTop = headTopY - towerH * 0.82f

        // 1. 迷你城堡尖塔圓錐屋頂
        val spireTipY = towerTop - unit * 0.165f
        val roofPath = Path().apply {
            moveTo(cx, spireTipY)
            lineTo(cx + towerW * 0.62f, towerTop + unit * 0.015f)
            quadraticTo(cx, towerTop + unit * 0.04f, cx - towerW * 0.62f, towerTop + unit * 0.015f)
            close()
        }
        drawPath(path = roofPath, color = roofColor)
        drawPath(
            path = roofPath,
            color = outlineColor,
            style = Stroke(width = unit * 0.014f, join = StrokeJoin.Round)
        )

        // 2. 城堡塔頂隨風飄揚的小旗幟
        val poleTopY = spireTipY - unit * 0.078f
        drawLine(
            color = goldTrim,
            start = Offset(cx, spireTipY + unit * 0.005f),
            end = Offset(cx, poleTopY),
            strokeWidth = unit * 0.016f,
            cap = StrokeCap.Round
        )
        val waveShift = sin(flagWave) * unit * 0.018f
        val flagPath = Path().apply {
            moveTo(cx, poleTopY)
            quadraticTo(
                cx + unit * 0.06f, poleTopY + unit * 0.008f + waveShift,
                cx + unit * 0.115f, poleTopY + unit * 0.025f - waveShift * 0.5f
            )
            lineTo(cx, poleTopY + unit * 0.056f)
            close()
        }
        drawPath(path = flagPath, color = flagColor)

        // 3. 迷你城堡圓潤城牆冠座
        drawRoundRect(
            color = wallColor,
            topLeft = Offset(towerLeft, towerTop),
            size = Size(towerW, towerH),
            cornerRadius = CornerRadius(unit * 0.03f, unit * 0.03f)
        )

        // 4. 三顆超可愛迷你小城垛（Castle Battlements）
        val crenelW = towerW * 0.24f
        val crenelH = unit * 0.042f
        val crenelOffsets = listOf(-towerW * 0.36f, -crenelW / 2f, towerW * 0.36f - crenelW)
        crenelOffsets.forEach { dx ->
            drawRoundRect(
                color = wallColor,
                topLeft = Offset(cx + dx, towerTop - crenelH * 0.52f),
                size = Size(crenelW, crenelH),
                cornerRadius = CornerRadius(unit * 0.016f, unit * 0.016f)
            )
        }

        // 城牆底部金色皇冠緞帶
        drawRoundRect(
            color = goldTrim,
            topLeft = Offset(towerLeft - unit * 0.012f, towerTop + towerH - unit * 0.032f),
            size = Size(towerW + unit * 0.024f, unit * 0.032f),
            cornerRadius = CornerRadius(unit * 0.018f, unit * 0.018f)
        )

        // 城堡塔身可愛金色迷你拱形小窗
        drawRoundRect(
            color = roofColor.copy(alpha = 0.85f),
            topLeft = Offset(cx - unit * 0.022f, towerTop + unit * 0.025f),
            size = Size(unit * 0.044f, unit * 0.052f),
            cornerRadius = CornerRadius(unit * 0.022f, unit * 0.022f)
        )

        drawRoundRect(
            color = outlineColor,
            topLeft = Offset(towerLeft, towerTop),
            size = Size(towerW, towerH),
            cornerRadius = CornerRadius(unit * 0.03f, unit * 0.03f),
            style = Stroke(width = unit * 0.014f)
        )
    }
}

private fun DrawScope.drawKawaiiFace(
    cx: Float,
    cy: Float,
    unit: Float,
    mood: SpriteMood,
    isStartled: Boolean,
    eyeOpenness: Float,
    eyeInk: Color,
    blushColor: Color
) {
    val eyeDx = unit * 0.112f
    val eyeY = cy - unit * 0.018f
    val eyeRadius = unit * 0.056f

    // 粉嫩軟萌腮紅（驚嚇時臉頰更紅嫩有害羞驚慌感）
    val blushAlpha = when {
        isStartled -> 0.68f
        mood == SpriteMood.HAPPY || mood == SpriteMood.GENTLE_CARE -> 0.52f
        else -> 0.36f
    }
    listOf(-1f, 1f).forEach { dir ->
        val blushCenter = Offset(cx + dir * unit * 0.168f, eyeY + unit * 0.068f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blushColor.copy(alpha = blushAlpha), Color.Transparent),
                center = blushCenter,
                radius = unit * 0.072f
            ),
            radius = unit * 0.072f,
            center = blushCenter
        )
    }

    // 雙眼（被點到驚嚇時變成睜大白眼圈 O_O + 縮小瞳孔 + 挑起小眉毛）
    listOf(-1f, 1f).forEach { dir ->
        val ex = cx + dir * eyeDx
        when {
            isStartled -> {
                val bigR = eyeRadius * 1.18f
                val eyeCenter = Offset(ex, eyeY - unit * 0.008f)
                drawCircle(color = Color.White, radius = bigR, center = eyeCenter)
                drawCircle(
                    color = eyeInk,
                    radius = bigR,
                    center = eyeCenter,
                    style = Stroke(width = unit * 0.022f)
                )
                drawCircle(color = eyeInk, radius = eyeRadius * 0.42f, center = eyeCenter)
                drawCircle(
                    color = Color.White,
                    radius = eyeRadius * 0.16f,
                    center = Offset(ex - eyeRadius * 0.14f, eyeY - eyeRadius * 0.24f)
                )
                val browY = eyeY - bigR - unit * 0.024f
                drawLine(
                    color = eyeInk,
                    start = Offset(ex - dir * eyeRadius * 0.55f, browY - unit * 0.014f),
                    end = Offset(ex + dir * eyeRadius * 0.65f, browY + unit * 0.014f),
                    strokeWidth = unit * 0.020f,
                    cap = StrokeCap.Round
                )
            }

            mood == SpriteMood.HAPPY -> {
                // 超開心彎彎月牙笑眼 ◠ ◠
                val smileEye = Path().apply {
                    moveTo(ex - eyeRadius * 0.95f, eyeY + eyeRadius * 0.2f)
                    quadraticTo(ex, eyeY - eyeRadius * 1.05f, ex + eyeRadius * 0.95f, eyeY + eyeRadius * 0.2f)
                }
                drawPath(
                    path = smileEye,
                    color = eyeInk,
                    style = Stroke(width = unit * 0.028f, cap = StrokeCap.Round)
                )
            }

            eyeOpenness < 0.22f -> {
                // 溫柔眨眼弧線
                val blinkArc = Path().apply {
                    moveTo(ex - eyeRadius * 0.9f, eyeY)
                    quadraticTo(ex, eyeY + eyeRadius * 0.55f, ex + eyeRadius * 0.9f, eyeY)
                }
                drawPath(
                    path = blinkArc,
                    color = eyeInk,
                    style = Stroke(width = unit * 0.024f, cap = StrokeCap.Round)
                )
            }

            else -> {
                // 水汪汪大圓眼 + 雙層星光眼神光
                val h = (eyeRadius * 2.1f * eyeOpenness).coerceAtLeast(unit * 0.022f)
                val w = eyeRadius * 1.85f
                val lookShiftY = if (mood == SpriteMood.THINKING) -unit * 0.014f else 0f
                drawOval(
                    color = eyeInk,
                    topLeft = Offset(ex - w / 2f, eyeY - h / 2f + lookShiftY),
                    size = Size(w, h)
                )
                // 大眼神光
                drawCircle(
                    color = Color.White,
                    radius = eyeRadius * 0.38f,
                    center = Offset(ex - eyeRadius * 0.26f, eyeY - eyeRadius * 0.26f + lookShiftY)
                )
                // 小星光眼神光
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = eyeRadius * 0.18f,
                    center = Offset(ex + eyeRadius * 0.24f, eyeY + eyeRadius * 0.24f + lookShiftY)
                )
            }
        }
    }

    // 軟萌小嘴巴（驚嚇小 O 嘴 / 可愛貓咪微笑 w / 思考小 o / 溫柔小弧線）
    val mouthY = eyeY + unit * 0.068f
    when {
        isStartled -> {
            val mw = unit * 0.064f
            val mh = unit * 0.078f
            drawOval(
                color = blushColor.copy(alpha = 0.72f),
                topLeft = Offset(cx - mw / 2f, mouthY - unit * 0.012f),
                size = Size(mw, mh)
            )
            drawOval(
                color = eyeInk,
                topLeft = Offset(cx - mw / 2f, mouthY - unit * 0.012f),
                size = Size(mw, mh),
                style = Stroke(width = unit * 0.020f)
            )
        }

        mood == SpriteMood.THINKING -> {
            // 思考時可愛的迷你小圓嘴 "o"
            drawCircle(
                color = eyeInk.copy(alpha = 0.88f),
                radius = unit * 0.024f,
                center = Offset(cx, mouthY + unit * 0.008f),
                style = Stroke(width = unit * 0.018f)
            )
        }

        mood == SpriteMood.GENTLE_CARE -> {
            // 溫柔暖心小微笑
            val softSmile = Path().apply {
                moveTo(cx - unit * 0.042f, mouthY + unit * 0.004f)
                quadraticTo(cx, mouthY + unit * 0.042f, cx + unit * 0.042f, mouthY + unit * 0.004f)
            }
            drawPath(
                path = softSmile,
                color = eyeInk,
                style = Stroke(width = unit * 0.021f, cap = StrokeCap.Round)
            )
        }

        else -> {
            // 可愛小精靈雙弧微笑（像軟萌小貓咪的 ◡◡ 微笑）
            val cuteMouth = Path().apply {
                moveTo(cx - unit * 0.058f, mouthY)
                quadraticTo(cx - unit * 0.028f, mouthY + unit * 0.044f, cx, mouthY + unit * 0.008f)
                quadraticTo(cx + unit * 0.028f, mouthY + unit * 0.044f, cx + unit * 0.058f, mouthY)
            }
            drawPath(
                path = cuteMouth,
                color = eyeInk,
                style = Stroke(width = unit * 0.021f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

/**
 * 卡通驚嚇特效：頭側亮眼驚嘆號「!」、三條放射狀驚嚇線與飛出的藍色小冷汗 💧。
 */
private fun DrawScope.drawStartledShockBurst(
    cx: Float,
    cy: Float,
    unit: Float,
    accentColor: Color,
    sparkleGold: Color
) {
    // 右上驚嘆號「!」
    val exX = cx + unit * 0.38f
    val exTopY = cy - unit * 0.36f
    drawLine(
        color = accentColor,
        start = Offset(exX, exTopY),
        end = Offset(exX, exTopY + unit * 0.14f),
        strokeWidth = unit * 0.036f,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = accentColor,
        radius = unit * 0.025f,
        center = Offset(exX, exTopY + unit * 0.205f)
    )

    // 左上三條放射驚嚇線
    val bx = cx - unit * 0.34f
    val by = cy - unit * 0.28f
    drawLine(
        color = sparkleGold,
        start = Offset(bx, by),
        end = Offset(bx - unit * 0.09f, by - unit * 0.07f),
        strokeWidth = unit * 0.028f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = sparkleGold,
        start = Offset(bx - unit * 0.02f, by + unit * 0.08f),
        end = Offset(bx - unit * 0.11f, by + unit * 0.06f),
        strokeWidth = unit * 0.028f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = sparkleGold,
        start = Offset(bx + unit * 0.06f, by - unit * 0.06f),
        end = Offset(bx + unit * 0.04f, by - unit * 0.16f),
        strokeWidth = unit * 0.028f,
        cap = StrokeCap.Round
    )

    // 右頰飛出的可愛藍色小冷汗
    val dropX = cx + unit * 0.32f
    val dropY = cy - unit * 0.04f
    val dropR = unit * 0.045f
    val dropPath = Path().apply {
        moveTo(dropX, dropY - dropR * 1.5f)
        quadraticTo(dropX + dropR * 1.1f, dropY + dropR * 0.2f, dropX, dropY + dropR)
        quadraticTo(dropX - dropR * 1.1f, dropY + dropR * 0.2f, dropX, dropY - dropR * 1.5f)
        close()
    }
    drawPath(path = dropPath, color = Color(0xFF5CC6F2))
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + inner * 0.45f, center.y - inner * 0.45f, center.x + radius, center.y)
        quadraticTo(center.x + inner * 0.45f, center.y + inner * 0.45f, center.x, center.y + radius)
        quadraticTo(center.x - inner * 0.45f, center.y + inner * 0.45f, center.x - radius, center.y)
        quadraticTo(center.x - inner * 0.45f, center.y - inner * 0.45f, center.x, center.y - radius)
        close()
    }
    drawPath(path = path, color = color)
}
