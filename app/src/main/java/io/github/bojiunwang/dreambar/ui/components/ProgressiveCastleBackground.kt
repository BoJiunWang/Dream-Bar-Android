package io.github.bojiunwang.dreambar.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.FireworkGold
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.LocalIsDarkTheme
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 檔案層級：UI / 夢想城堡 2.0 動態建築畫布（ProgressiveCastleCanvas）
 * 套用模式：Multi-Stage Procedural Canvas Artwork + Zero-Allocation `drawWithCache` + Day/Night Palette
 * 原生 API：Jetpack Compose `drawWithCache`、M3 Expressive `MotionScheme.slowSpatialSpec()`
 *
 * 為什麼這樣設計（Why）：
 * 1. **真正 6 階段建築彈簧升起**：捨棄舊版水平 `clipRect` 硬切「水塔式」裁切，改為將地基石台、
 *    外城牆＋交錯磚紋與拱門、左右立體圓柱雙衛塔、中央主堡＋玫瑰窗與尖塔、暖琥珀光暈窗戶、
 *    飄揚旗幟與金色星塵拆成 6 個獨立子組件依序彈簧生長，忠實呈現築巢故事。
 * 2. **修復深色模式黑窗與烏雲 Bug**：舊版窗光與雲朵誤取 `surfaceContainerLowest`（深色模式為 `#080B0F`），
 *    新版明確區分 `LocalIsDarkTheme` 日夜天色：淺色呈晨曦柔光雲層與暖陽，深色呈星夜天幕、彎月與
 *    向外漫射柔和光暈的暖金窗火。
 * 3. **零配置 120fps 渲染**：靜態輪廓 `Path`、虛線 `PathEffect`、星群座標與尺寸相關筆刷全數於
 *    `drawWithCache` 預建；且僅在可見天際雲朵或高進度旗幟／星塵且未開啟減少動態時才啟動無限迴圈。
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
 * - [HERO_SCENIC]：用於主視覺卡內，右側清晰呈現彩繪城堡與日夜天色，左側柔和留白保文字清晰。
 * - [PAGE_AMBIENT]：用於分頁最底層柔和背景，低透明度常駐。
 * - [CARD_WATERMARK]：用於單筆房貸卡片右下角，精巧呈現該筆房貸各自的城堡進度。
 * - [DASHBOARD_MINI]：用於總覽主視覺卡內嵌小舞台，乾淨精巧地呈現築巢城堡進度。
 */
enum class CastleBackdropStyle {
    HERO_SCENIC,
    PAGE_AMBIENT,
    CARD_WATERMARK,
    DASHBOARD_MINI
}

private fun stageT(progress: Float, start: Float, end: Float): Float {
    if (progress <= start) return 0f
    if (progress >= end) return 1f
    val u = (progress - start) / (end - start)
    // 平滑 EaseOutCubic 讓建築升起時具備輕柔落位感
    val inv = 1f - u
    return 1f - inv * inv * inv
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProgressiveCastleCanvas(
    progress: Float,
    modifier: Modifier = Modifier,
    style: CastleBackdropStyle = CastleBackdropStyle.HERO_SCENIC
) {
    val clampedTarget = progress.coerceIn(0f, 1f)
    val reducedMotion = MaterialTheme.reducedMotion
    val motion = MaterialTheme.motionScheme
    val isDark = LocalIsDarkTheme.current

    val animatedProgressState by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = motion.slowSpatialSpec(),
        label = "castle_build_progress"
    )
    val animatedProgress = if (reducedMotion) clampedTarget else animatedProgressState.coerceIn(0f, 1f)

    // 偵測進度上升時觸發 1.1 秒金色築磚微光回饋
    var previousTarget by remember { mutableFloatStateOf(clampedTarget) }
    val buildBurstAnim = remember { Animatable(0f) }
    LaunchedEffect(clampedTarget, reducedMotion) {
        if (!reducedMotion && clampedTarget > previousTarget + 0.005f) {
            buildBurstAnim.snapTo(1f)
            buildBurstAnim.animateTo(0f, animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing))
        }
        previousTarget = clampedTarget
    }

    // 僅在需要動態氛圍（有雲／星夜／飄旗／星塵）且未開啟減少動態時啟動無限迴圈
    val showSkyDetails = style == CastleBackdropStyle.HERO_SCENIC || style == CastleBackdropStyle.PAGE_AMBIENT
    val shouldAnimateAmbient = !reducedMotion && (showSkyDetails || animatedProgress >= 0.82f)
    val wavePhase: Float
    val sparklePulse: Float
    if (shouldAnimateAmbient) {
        val infiniteTransition = rememberInfiniteTransition(label = "castle_ambient_motion")
        val wave by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "castle_flag_wave"
        )
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "castle_sparkle_pulse"
        )
        wavePhase = wave
        sparklePulse = pulse
    } else {
        wavePhase = 0f
        sparklePulse = 0.88f
    }

    val colorScheme = MaterialTheme.colorScheme
    val paidOffColor = MaterialTheme.semanticColors.paidOff

    val alphaScale = when (style) {
        CastleBackdropStyle.HERO_SCENIC -> 1f
        CastleBackdropStyle.DASHBOARD_MINI -> 0.96f
        CastleBackdropStyle.PAGE_AMBIENT -> 0.45f
        CastleBackdropStyle.CARD_WATERMARK -> 0.42f
    }

    // 明確區分日／夜色盤：淺色晨曦柔光、深色星夜暖金窗火（徹底消除深色黑窗與烏雲）
    val skyTopColor = if (isDark) {
        lerp(Color(0xFF0C1528), colorScheme.primaryContainer, 0.25f).copy(alpha = 0.42f * alphaScale)
    } else {
        lerp(colorScheme.primaryContainer, Color(0xFFFFFFFF), 0.30f).copy(alpha = 0.38f * alphaScale)
    }
    val celestialColor = if (isDark) {
        Color(0xFFFFF3C4).copy(alpha = 0.85f * alphaScale)
    } else {
        lerp(FireworkGold, Color(0xFFFFFFFF), 0.45f).copy(alpha = 0.65f * alphaScale)
    }
    val cloudColor = if (isDark) {
        colorScheme.onPrimaryContainer.copy(alpha = 0.14f * alphaScale)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.56f * alphaScale)
    }
    val hillBackColor = if (isDark) {
        lerp(colorScheme.primaryContainer, Color(0xFF14243D), 0.5f).copy(alpha = 0.32f * alphaScale)
    } else {
        colorScheme.primary.copy(alpha = 0.12f * alphaScale)
    }
    val hillFrontColor = if (isDark) {
        lerp(colorScheme.primaryContainer, Color(0xFF0D1A2E), 0.4f).copy(alpha = 0.48f * alphaScale)
    } else {
        colorScheme.primary.copy(alpha = 0.20f * alphaScale)
    }
    val blueprintColor = if (isDark) {
        colorScheme.primary.copy(alpha = 0.30f * alphaScale)
    } else {
        colorScheme.onPrimaryContainer.copy(alpha = 0.24f * alphaScale)
    }

    // 實體石材與屋頂採用高不透明度層次配色，避免半透明重疊產生混濁色帶
    val stoneLight = if (isDark) {
        lerp(colorScheme.surfaceContainerHighest, colorScheme.primary, 0.22f)
    } else {
        lerp(colorScheme.primaryContainer, Color(0xFFF6F9FD), 0.48f)
    }.copy(alpha = 0.92f * alphaScale)
    val stoneMid = if (isDark) {
        lerp(colorScheme.surfaceContainerHigh, colorScheme.primary, 0.16f)
    } else {
        lerp(colorScheme.primaryContainer, colorScheme.primary, 0.20f)
    }.copy(alpha = 0.94f * alphaScale)
    val stoneDark = if (isDark) {
        lerp(colorScheme.surfaceContainer, Color(0xFF0D1729), 0.25f)
    } else {
        lerp(colorScheme.secondary, colorScheme.primaryContainer, 0.42f)
    }.copy(alpha = 0.94f * alphaScale)
    val keepFront = if (isDark) {
        lerp(colorScheme.primaryContainer, colorScheme.primary, 0.30f)
    } else {
        lerp(colorScheme.primary, colorScheme.primaryContainer, 0.56f)
    }.copy(alpha = 0.96f * alphaScale)
    val keepShade = if (isDark) {
        lerp(colorScheme.primaryContainer, Color(0xFF0E1B30), 0.42f)
    } else {
        lerp(colorScheme.primary, colorScheme.primaryContainer, 0.36f)
    }.copy(alpha = 0.96f * alphaScale)
    val roofLit = if (isDark) {
        lerp(colorScheme.tertiary, Color(0xFF9EEAF5), 0.22f)
    } else {
        lerp(colorScheme.tertiary, colorScheme.primaryContainer, 0.18f)
    }.copy(alpha = 0.96f * alphaScale)
    val roofDark = if (isDark) {
        lerp(colorScheme.tertiaryContainer, Color(0xFF092833), 0.32f)
    } else {
        lerp(colorScheme.tertiary, Color(0xFF0A2C38), 0.28f)
    }.copy(alpha = 0.96f * alphaScale)
    val gateColor = if (isDark) {
        Color(0xFF09101C).copy(alpha = 0.88f * alphaScale)
    } else {
        colorScheme.onPrimaryContainer.copy(alpha = 0.72f * alphaScale)
    }
    val mortarColor = if (isDark) {
        Color(0xFF070C14).copy(alpha = 0.28f * alphaScale)
    } else {
        colorScheme.onPrimaryContainer.copy(alpha = 0.16f * alphaScale)
    }
    // 暖琥珀窗光：淺色溫潤金黃、深色明亮琥珀＋外漫射光暈
    val windowLitColor = if (isDark) {
        Color(0xFFFFE082).copy(alpha = 0.95f * alphaScale)
    } else {
        lerp(FireworkGold, Color(0xFFFFF8E1), 0.35f).copy(alpha = 0.96f * alphaScale)
    }
    val windowHaloColor = FireworkGold.copy(alpha = (if (isDark) 0.42f else 0.24f) * alphaScale)
    val windowUnlitColor = if (isDark) {
        Color(0xFF152236).copy(alpha = 0.85f * alphaScale)
    } else {
        colorScheme.onPrimaryContainer.copy(alpha = 0.22f * alphaScale)
    }
    val flagColor = paidOffColor.copy(alpha = 0.92f * alphaScale)
    val goldAccent = FireworkGold.copy(alpha = 0.90f * alphaScale)
    val starColor = if (isDark) Color(0xFFFFF3C4) else FireworkGold

    // 可變 Path 緩衝重用（避免每幀 new Path）
    val dynamicFlagPath = remember { Path() }

    Box(
        modifier = modifier.drawWithCache {
            if (size.width <= 0f || size.height <= 0f) {
                return@drawWithCache onDrawBehind { }
            }

            // 計算城堡座標框（Hero 偏右下留白給左側數字；Ambient 置中沉底；Card 水印置右下）
            val castleBounds = when (style) {
                CastleBackdropStyle.HERO_SCENIC -> {
                    val castleW = (size.width * 0.54f).coerceIn(124f, 440f)
                    val castleH = (size.height * 0.82f).coerceAtMost(castleW * 0.92f)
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
                        left = size.width - castleW - 10f,
                        top = size.height - castleH - 6f,
                        right = size.width - 10f,
                        bottom = size.height - 6f
                    )
                }
                CastleBackdropStyle.DASHBOARD_MINI -> {
                    val padX = size.width * 0.06f
                    val padTop = size.height * 0.08f
                    val padBottom = size.height * 0.06f
                    val availW = (size.width - padX * 2f).coerceAtLeast(1f)
                    val availH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    val castleW = availW.coerceAtMost(availH / 0.84f)
                    val castleH = castleW * 0.84f
                    val left = (size.width - castleW) / 2f
                    Rect(
                        left = left,
                        top = size.height - padBottom - castleH,
                        right = left + castleW,
                        bottom = size.height - padBottom
                    )
                }
            }

            val w = castleBounds.width
            val h = castleBounds.height
            val l = castleBounds.left
            val b = castleBounds.bottom

            val skyBrush = Brush.verticalGradient(
                colors = listOf(skyTopColor, Color.Transparent),
                startY = 0f,
                endY = size.height * 0.88f
            )
            val celestialCenter = Offset(
                x = if (isDark) size.width * 0.86f else size.width * 0.78f,
                y = size.height * 0.22f
            )
            val celestialRadius = minOf(size.width, size.height) * 0.14f
            val celestialHaloBrush = Brush.radialGradient(
                colors = listOf(celestialColor.copy(alpha = celestialColor.alpha * 0.55f), Color.Transparent),
                center = celestialCenter,
                radius = celestialRadius * 2.4f
            )
            // 使用 Path 差集預建真正的透明彎月輪廓，避免實色遮罩圓壓在光暈上產生黑圈
            val crescentMoonPath = if (isDark) {
                val fullMoon = Path().apply {
                    addOval(Rect(center = celestialCenter, radius = celestialRadius * 0.52f))
                }
                val cutout = Path().apply {
                    addOval(
                        Rect(
                            center = Offset(
                                celestialCenter.x + celestialRadius * 0.22f,
                                celestialCenter.y - celestialRadius * 0.12f
                            ),
                            radius = celestialRadius * 0.44f
                        )
                    )
                }
                Path.combine(PathOperation.Difference, fullMoon, cutout)
            } else {
                null
            }

            val backHillPath = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, b - size.height * 0.04f)
                cubicTo(
                    size.width * 0.26f, b - size.height * 0.15f,
                    size.width * 0.56f, b + size.height * 0.02f,
                    size.width, b - size.height * 0.09f
                )
                lineTo(size.width, size.height)
                close()
            }
            val frontHillPath = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, b + size.height * 0.02f)
                cubicTo(
                    size.width * 0.34f, b - size.height * 0.06f,
                    size.width * 0.68f, b - size.height * 0.09f,
                    size.width, b + size.height * 0.01f
                )
                lineTo(size.width, size.height)
                close()
            }

            val dashStroke = Stroke(
                width = (if (style == CastleBackdropStyle.DASHBOARD_MINI) 1.6f else 2.0f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)
            )

            // 預建完整城堡藍圖輪廓（即使 0% 也優雅預告夢想城堡輪廓）
            val blueprintPath = Path().apply {
                moveTo(l + w * 0.05f, b)
                lineTo(l + w * 0.05f, b - h * 0.56f)
                lineTo(l + w * 0.14f, b - h * 0.78f)
                lineTo(l + w * 0.23f, b - h * 0.56f)
                lineTo(l + w * 0.23f, b - h * 0.43f)
                lineTo(l + w * 0.34f, b - h * 0.43f)
                lineTo(l + w * 0.34f, b - h * 0.72f)
                lineTo(l + w * 0.50f, b - h * 0.96f)
                lineTo(l + w * 0.66f, b - h * 0.72f)
                lineTo(l + w * 0.66f, b - h * 0.43f)
                lineTo(l + w * 0.77f, b - h * 0.43f)
                lineTo(l + w * 0.77f, b - h * 0.56f)
                lineTo(l + w * 0.86f, b - h * 0.78f)
                lineTo(l + w * 0.95f, b - h * 0.56f)
                lineTo(l + w * 0.95f, b)
                close()
            }

            // 預建彎曲小徑 Path（城堡拱門向外延伸）
            val pathwayPath = Path().apply {
                moveTo(l + w * 0.43f, b)
                quadraticTo(l + w * 0.48f, b + h * 0.04f, l + w * 0.39f, b + h * 0.09f)
                lineTo(l + w * 0.61f, b + h * 0.09f)
                quadraticTo(l + w * 0.54f, b + h * 0.04f, l + w * 0.57f, b)
                close()
            }

            // 預建 3 停點立體圓柱漸層筆刷（左右衛塔與中央主堡）
            val towerW = w * 0.18f
            val leftTowerX = l + w * 0.05f
            val rightTowerX = l + w * 0.77f
            val leftTowerBrush = Brush.horizontalGradient(
                colors = listOf(stoneLight, stoneMid, stoneDark),
                startX = leftTowerX,
                endX = leftTowerX + towerW
            )
            val rightTowerBrush = Brush.horizontalGradient(
                colors = listOf(stoneLight, stoneMid, stoneDark),
                startX = rightTowerX,
                endX = rightTowerX + towerW
            )
            val keepLeft = l + w * 0.34f
            val keepW = w * 0.32f
            val keepBrush = Brush.horizontalGradient(
                colors = listOf(keepFront, stoneMid, keepShade),
                startX = keepLeft,
                endX = keepLeft + keepW
            )

            // 預建星夜固定星群座標（0..1 正規化，避免每幀隨機跳動與配置）
            val nightStars = listOf(
                Triple(0.08f, 0.16f, 2.2f),
                Triple(0.22f, 0.12f, 1.8f),
                Triple(0.38f, 0.24f, 1.5f),
                Triple(0.52f, 0.10f, 2.3f),
                Triple(0.64f, 0.22f, 1.6f),
                Triple(0.72f, 0.12f, 2.0f),
                Triple(0.92f, 0.15f, 1.9f),
                Triple(0.94f, 0.36f, 1.6f),
                Triple(0.16f, 0.32f, 1.4f),
                Triple(0.46f, 0.30f, 1.4f)
            )

            // 預建慶祝星芒位置（相對於城堡）
            val sparkleOffsets = listOf(
                Triple(l + w * 0.30f, b - h * 0.90f, w * 0.032f),
                Triple(l + w * 0.70f, b - h * 0.92f, w * 0.028f),
                Triple(l + w * 0.50f, b - h * 1.07f, w * 0.036f),
                Triple(l + w * 0.07f, b - h * 0.85f, w * 0.024f),
                Triple(l + w * 0.93f, b - h * 0.85f, w * 0.024f)
            )

            onDrawBehind {
                val p = animatedProgress

                // 1. 天空漸層、日夜星象與遠近山嵐
                if (showSkyDetails) {
                    drawRect(brush = skyBrush)
                    drawCircle(
                        brush = celestialHaloBrush,
                        radius = celestialRadius * 2.4f,
                        center = celestialCenter
                    )
                    if (isDark) {
                        // 真正透明差集彎月（不遮蔽後方柔光暈與星夜天幕）
                        if (crescentMoonPath != null) {
                            drawPath(path = crescentMoonPath, color = celestialColor)
                        }
                        // 閃爍星群
                        nightStars.forEachIndexed { idx, (sx, sy, sr) ->
                            val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(wavePhase + idx * 0.9f))
                            drawCircle(
                                color = starColor.copy(alpha = 0.78f * twinkle * alphaScale),
                                radius = sr,
                                center = Offset(size.width * sx, size.height * sy)
                            )
                        }
                    } else {
                        // 柔和晨曦日輪
                        drawCircle(
                            color = celestialColor.copy(alpha = celestialColor.alpha * 0.72f),
                            radius = celestialRadius * 0.55f,
                            center = celestialCenter
                        )
                    }

                    // 緩緩漂浮的層次雲朵
                    drawLayeredCloud(
                        center = Offset(
                            castleBounds.left + w * 0.12f + sin(wavePhase * 0.5f) * 6f,
                            castleBounds.top + h * 0.16f
                        ),
                        scale = w * 0.075f,
                        color = cloudColor
                    )
                    drawLayeredCloud(
                        center = Offset(
                            castleBounds.right - w * 0.10f - sin(wavePhase * 0.5f) * 5f,
                            castleBounds.top + h * 0.09f
                        ),
                        scale = w * 0.060f,
                        color = cloudColor
                    )

                    drawPath(backHillPath, color = hillBackColor)
                    drawPath(frontHillPath, color = hillFrontColor)
                }

                // 2. 建築藍圖虛線輪廓（隨主堡完成逐步淡出，0% 時最清晰）
                val blueprintAlpha = (1f - stageT(p, 0.70f, 0.96f) * 0.72f).coerceIn(0.28f, 1f)
                drawPath(
                    path = blueprintPath,
                    color = blueprintColor.copy(alpha = blueprintColor.alpha * blueprintAlpha),
                    style = dashStroke
                )

                // ==================== 6 階段真正建築彈簧生長 ====================
                val foundationT = stageT(p, 0.00f, 0.22f)
                val wallT = stageT(p, 0.14f, 0.46f)
                val leftTowerT = stageT(p, 0.36f, 0.66f)
                val rightTowerT = stageT(p, 0.44f, 0.74f)
                val keepT = stageT(p, 0.62f, 0.92f)
                val windowGlowT = stageT(p, 0.74f, 0.98f)
                val flagT = stageT(p, 0.82f, 0.97f)
                val sparkleT = stageT(p, 0.94f, 1.00f)

                val windowColor = lerp(windowUnlitColor, windowLitColor, windowGlowT)
                val windowGlowStrength = if (p >= 0.90f) windowGlowT * (0.78f + 0.22f * sparklePulse) else windowGlowT

                // 階段 4（繪製順序在後面，形成正確前後景深）：中央主堡與尖塔
                if (keepT > 0.01f) {
                    val fullKeepH = h * 0.62f
                    val curKeepH = fullKeepH * keepT
                    val keepTop = (b - h * 0.10f) - curKeepH
                    drawRect(
                        brush = keepBrush,
                        topLeft = Offset(keepLeft, keepTop),
                        size = Size(keepW, curKeepH)
                    )
                    // 主堡城垛與尖塔屋頂隨主堡升至 65% 後綻出
                    val spireT = stageT(keepT, 0.55f, 1.0f)
                    if (spireT > 0.01f) {
                        val merlonCount = 5
                        val merlonW = keepW / (merlonCount * 2 - 1)
                        val merlonH = h * 0.045f * spireT
                        for (i in 0 until merlonCount) {
                            drawRect(
                                color = keepFront,
                                topLeft = Offset(keepLeft + i * merlonW * 2f, keepTop - merlonH),
                                size = Size(merlonW, merlonH)
                            )
                        }
                        val roofH = h * 0.24f * spireT
                        val roofPath = dynamicFlagPath.apply {
                            reset()
                            moveTo(keepLeft - w * 0.025f, keepTop)
                            lineTo(l + w * 0.50f, keepTop - roofH)
                            lineTo(keepLeft + keepW + w * 0.025f, keepTop)
                            close()
                        }
                        drawPath(roofPath, color = roofDark)
                        // 屋頂受光左斜面，增加 2.5D 立體感
                        val roofLitPath = Path().apply {
                            moveTo(keepLeft - w * 0.025f, keepTop)
                            lineTo(l + w * 0.50f, keepTop - roofH)
                            lineTo(l + w * 0.50f, keepTop)
                            close()
                        }
                        drawPath(roofLitPath, color = roofLit)
                        // 屋簷下陰影
                        drawLine(
                            color = mortarColor,
                            start = Offset(keepLeft, keepTop + 2f),
                            end = Offset(keepLeft + keepW, keepTop + 2f),
                            strokeWidth = 3f
                        )
                    }
                    // 中央主堡玫瑰圓窗與雙拱窗
                    if (keepT > 0.72f) {
                        val winAlpha = stageT(keepT, 0.72f, 0.96f)
                        val roseCenter = Offset(l + w * 0.50f, keepTop + fullKeepH * 0.14f)
                        val roseR = w * 0.038f
                        if (windowGlowStrength > 0.08f) {
                            drawCircle(
                                color = windowHaloColor.copy(alpha = windowHaloColor.alpha * windowGlowStrength * winAlpha),
                                radius = roseR * 2.1f,
                                center = roseCenter
                            )
                        }
                        drawCircle(
                            color = windowColor.copy(alpha = windowColor.alpha * winAlpha),
                            radius = roseR,
                            center = roseCenter
                        )
                        drawArchedLitWindow(
                            centerX = l + w * 0.43f,
                            topY = keepTop + fullKeepH * 0.25f,
                            width = w * 0.052f,
                            height = h * 0.095f,
                            windowColor = windowColor.copy(alpha = windowColor.alpha * winAlpha),
                            haloColor = windowHaloColor.copy(alpha = windowHaloColor.alpha * windowGlowStrength * winAlpha),
                            showHalo = windowGlowStrength > 0.08f,
                            pathBuffer = dynamicFlagPath
                        )
                        drawArchedLitWindow(
                            centerX = l + w * 0.57f,
                            topY = keepTop + fullKeepH * 0.25f,
                            width = w * 0.052f,
                            height = h * 0.095f,
                            windowColor = windowColor.copy(alpha = windowColor.alpha * winAlpha),
                            haloColor = windowHaloColor.copy(alpha = windowHaloColor.alpha * windowGlowStrength * winAlpha),
                            showHalo = windowGlowStrength > 0.08f,
                            pathBuffer = dynamicFlagPath
                        )
                    }
                }

                // 階段 3：左右立體圓柱雙衛塔（微錯開升起）
                if (leftTowerT > 0.01f) {
                    drawWatchTower(
                        x = leftTowerX,
                        width = towerW,
                        baseY = b - h * 0.08f,
                        fullHeight = h * 0.48f,
                        roofFullHeight = h * 0.22f,
                        growth = leftTowerT,
                        bodyBrush = leftTowerBrush,
                        roofLit = roofLit,
                        roofDark = roofDark,
                        shadowColor = mortarColor,
                        windowColor = windowColor,
                        windowHaloColor = windowHaloColor,
                        windowGlowStrength = windowGlowStrength,
                        pathBuffer = dynamicFlagPath
                    )
                }
                if (rightTowerT > 0.01f) {
                    drawWatchTower(
                        x = rightTowerX,
                        width = towerW,
                        baseY = b - h * 0.08f,
                        fullHeight = h * 0.48f,
                        roofFullHeight = h * 0.22f,
                        growth = rightTowerT,
                        bodyBrush = rightTowerBrush,
                        roofLit = roofLit,
                        roofDark = roofDark,
                        shadowColor = mortarColor,
                        windowColor = windowColor,
                        windowHaloColor = windowHaloColor,
                        windowGlowStrength = windowGlowStrength,
                        pathBuffer = dynamicFlagPath
                    )
                }

                // 階段 2：前景外城牆、交錯石磚紋、城垛與拱形大門
                if (wallT > 0.01f) {
                    val wallLeft = l + w * 0.22f
                    val wallW = w * 0.56f
                    val fullWallH = h * 0.34f
                    val curWallH = fullWallH * wallT
                    val wallTop = (b - h * 0.09f) - curWallH

                    drawRect(
                        color = stoneLight,
                        topLeft = Offset(wallLeft, wallTop),
                        size = Size(wallW, curWallH)
                    )
                    // 交錯砌磚紋理（橫向＋錯位直向接縫）
                    val brickRows = 4
                    val rowSpacing = fullWallH / brickRows
                    for (r in 1 until brickRows) {
                        val ry = wallTop + rowSpacing * r
                        if (ry < b - h * 0.09f) {
                            drawLine(
                                color = mortarColor,
                                start = Offset(wallLeft + 2f, ry),
                                end = Offset(wallLeft + wallW - 2f, ry),
                                strokeWidth = 1.1f
                            )
                            val cols = 6
                            val stagger = if (r % 2 == 0) 0f else wallW / (cols * 2f)
                            for (c in 1 until cols) {
                                val cx = wallLeft + (wallW * c / cols) + stagger
                                if (cx < wallLeft + wallW - 4f) {
                                    drawLine(
                                        color = mortarColor.copy(alpha = mortarColor.alpha * 0.7f),
                                        start = Offset(cx, (ry - rowSpacing).coerceAtLeast(wallTop)),
                                        end = Offset(cx, ry),
                                        strokeWidth = 1.0f
                                    )
                                }
                            }
                        }
                    }

                    // 城垛與下沿陰影
                    val merlonT = stageT(wallT, 0.65f, 1.0f)
                    if (merlonT > 0.01f) {
                        val wallMerlons = 7
                        val merlonW = wallW / (wallMerlons * 2 - 1)
                        val merlonH = h * 0.042f * merlonT
                        for (i in 0 until wallMerlons) {
                            drawRect(
                                color = stoneLight,
                                topLeft = Offset(wallLeft + i * merlonW * 2f, wallTop - merlonH),
                                size = Size(merlonW, merlonH)
                            )
                        }
                        drawLine(
                            color = mortarColor,
                            start = Offset(wallLeft, wallTop + 1.5f),
                            end = Offset(wallLeft + wallW, wallTop + 1.5f),
                            strokeWidth = 2f
                        )
                    }

                    // 拱形大門與格柵
                    if (wallT > 0.55f) {
                        val gateT = stageT(wallT, 0.55f, 1.0f)
                        val gateW = w * 0.16f
                        val gateH = h * 0.23f * gateT
                        val gateLeft = l + w * 0.50f - gateW / 2f
                        val gateTop = b - gateH
                        val gatePath = dynamicFlagPath.apply {
                            reset()
                            moveTo(gateLeft, b)
                            lineTo(gateLeft, gateTop + gateW / 2f)
                            arcTo(
                                rect = Rect(gateLeft, gateTop, gateLeft + gateW, gateTop + gateW),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false
                            )
                            lineTo(gateLeft + gateW, b)
                            close()
                        }
                        // 石框外緣
                        drawPath(gatePath, color = gateColor)
                        drawPath(
                            gatePath,
                            color = stoneMid,
                            style = Stroke(width = (w * 0.012f).coerceAtLeast(1.4f))
                        )
                        // 城堡鐵閘門線
                        if (gateT > 0.7f) {
                            val barAlpha = (gateT - 0.7f) / 0.3f
                            val barColor = goldAccent.copy(alpha = 0.25f * barAlpha)
                            drawLine(
                                color = barColor,
                                start = Offset(gateLeft + gateW * 0.35f, gateTop + gateW * 0.25f),
                                end = Offset(gateLeft + gateW * 0.35f, b),
                                strokeWidth = 1.1f
                            )
                            drawLine(
                                color = barColor,
                                start = Offset(gateLeft + gateW * 0.65f, gateTop + gateW * 0.25f),
                                end = Offset(gateLeft + gateW * 0.65f, b),
                                strokeWidth = 1.1f
                            )
                        }
                    }

                    // 外城牆兩側小窗
                    if (wallT > 0.78f) {
                        val sideWinAlpha = stageT(wallT, 0.78f, 1.0f)
                        listOf(l + w * 0.31f, l + w * 0.69f).forEach { wx ->
                            drawArchedLitWindow(
                                centerX = wx,
                                topY = wallTop + fullWallH * 0.28f,
                                width = w * 0.042f,
                                height = h * 0.080f,
                                windowColor = windowColor.copy(alpha = windowColor.alpha * sideWinAlpha),
                                haloColor = windowHaloColor.copy(alpha = windowHaloColor.alpha * windowGlowStrength * sideWinAlpha),
                                showHalo = windowGlowStrength > 0.08f,
                                pathBuffer = dynamicFlagPath
                            )
                        }
                    }
                }

                // 階段 1：地基石台與迎賓步道
                if (foundationT > 0.01f) {
                    val foundH = h * 0.095f * foundationT
                    val foundW = w * 0.94f * (0.4f + 0.6f * foundationT)
                    val foundLeft = l + (w - foundW) / 2f
                    drawRoundRect(
                        color = stoneDark,
                        topLeft = Offset(foundLeft, b - foundH),
                        size = Size(foundW, foundH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    // 頂緣石階高光
                    drawLine(
                        color = stoneLight.copy(alpha = stoneLight.alpha * 0.75f),
                        start = Offset(foundLeft + 4f, b - foundH + 1.5f),
                        end = Offset(foundLeft + foundW - 4f, b - foundH + 1.5f),
                        strokeWidth = 1.8f,
                        cap = StrokeCap.Round
                    )
                    if (showSkyDetails && foundationT > 0.45f) {
                        drawPath(
                            pathwayPath,
                            color = stoneLight.copy(alpha = stoneLight.alpha * 0.55f * ((foundationT - 0.45f) / 0.55f))
                        )
                    }
                }

                // 階段 5：高進度升起三面迎風飄揚的皇家旗幟
                if (flagT > 0.01f) {
                    val peaks = listOf(
                        Triple(l + w * 0.50f, b - h * 0.96f, 1.0f),
                        Triple(leftTowerX + towerW / 2f, b - h * 0.78f, 0.78f),
                        Triple(rightTowerX + towerW / 2f, b - h * 0.78f, 0.78f)
                    )
                    peaks.forEachIndexed { idx, (px, py, sc) ->
                        val poleH = h * 0.115f * sc * flagT
                        val flagLen = w * 0.10f * sc
                        val flagH = h * 0.056f * sc
                        val flutter = sin(wavePhase + idx * 1.35f) * (flagH * 0.34f)
                        drawLine(
                            color = goldAccent.copy(alpha = goldAccent.alpha * flagT),
                            start = Offset(px, py + 2f),
                            end = Offset(px, py - poleH),
                            strokeWidth = (2.2f * sc).coerceAtLeast(1.4f),
                            cap = StrokeCap.Round
                        )
                        val pennant = dynamicFlagPath.apply {
                            reset()
                            moveTo(px, py - poleH)
                            quadraticTo(
                                px + flagLen * 0.55f,
                                py - poleH - flutter,
                                px + flagLen,
                                py - poleH + flagH * 0.46f + flutter * 0.6f
                            )
                            lineTo(px, py - poleH + flagH)
                            close()
                        }
                        drawPath(pennant, color = flagColor.copy(alpha = flagColor.alpha * flagT))
                    }
                }

                // 階段 6：接近完工綻放金色星芒與緩升星塵
                if (sparkleT > 0.01f && style != CastleBackdropStyle.CARD_WATERMARK) {
                    val starAlpha = sparkleT * sparklePulse
                    sparkleOffsets.forEachIndexed { idx, (sx, sy, radius) ->
                        val driftY = if (shouldAnimateAmbient) sin(wavePhase + idx * 1.1f) * 3.5f else 0f
                        drawFourPointStar(
                            cx = sx,
                            cy = sy + driftY,
                            radius = radius,
                            color = starColor.copy(alpha = 0.92f * starAlpha * alphaScale),
                            pathBuffer = dynamicFlagPath
                        )
                    }
                }

                // 進度推進瞬間的金色築磚閃光回饋
                val burst = buildBurstAnim.value
                if (burst > 0.01f) {
                    val bandY = b - h * (0.12f + p * 0.82f)
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                FireworkGold.copy(alpha = 0.85f * burst),
                                Color.Transparent
                            ),
                            startX = l,
                            endX = l + w
                        ),
                        start = Offset(l, bandY),
                        end = Offset(l + w, bandY),
                        strokeWidth = 3.5f * burst + 1f,
                        cap = StrokeCap.Round
                    )
                    for (i in 0 until 4) {
                        val px = l + w * (0.18f + i * 0.22f)
                        val py = bandY - (1f - burst) * h * 0.22f - i * 4f
                        drawFourPointStar(
                            cx = px,
                            cy = py,
                            radius = w * 0.025f * burst,
                            color = FireworkGold.copy(alpha = burst),
                            pathBuffer = dynamicFlagPath
                        )
                    }
                }
            }
        }
    )
}

private fun DrawScope.drawWatchTower(
    x: Float,
    width: Float,
    baseY: Float,
    fullHeight: Float,
    roofFullHeight: Float,
    growth: Float,
    bodyBrush: Brush,
    roofLit: Color,
    roofDark: Color,
    shadowColor: Color,
    windowColor: Color,
    windowHaloColor: Color,
    windowGlowStrength: Float,
    pathBuffer: Path
) {
    val curH = fullHeight * growth
    val top = baseY - curH
    drawRect(
        brush = bodyBrush,
        topLeft = Offset(x, top),
        size = Size(width, curH)
    )
    val roofT = stageT(growth, 0.52f, 1.0f)
    if (roofT > 0.01f) {
        val rh = roofFullHeight * roofT
        val cx = x + width / 2f
        val roofAll = pathBuffer.apply {
            reset()
            moveTo(x - width * 0.14f, top)
            lineTo(cx, top - rh)
            lineTo(x + width + width * 0.14f, top)
            close()
        }
        drawPath(roofAll, color = roofDark)
        val roofLeft = pathBuffer.apply {
            reset()
            moveTo(x - width * 0.14f, top)
            lineTo(cx, top - rh)
            lineTo(cx, top)
            close()
        }
        drawPath(roofLeft, color = roofLit)
        drawLine(
            color = shadowColor,
            start = Offset(x, top + 1.5f),
            end = Offset(x + width, top + 1.5f),
            strokeWidth = 2.5f
        )
    }
    if (growth > 0.72f) {
        val winAlpha = stageT(growth, 0.72f, 1.0f)
        drawArchedLitWindow(
            centerX = x + width / 2f,
            topY = top + fullHeight * 0.22f,
            width = width * 0.30f,
            height = fullHeight * 0.22f,
            windowColor = windowColor.copy(alpha = windowColor.alpha * winAlpha),
            haloColor = windowHaloColor.copy(alpha = windowHaloColor.alpha * windowGlowStrength * winAlpha),
            showHalo = windowGlowStrength > 0.08f,
            pathBuffer = pathBuffer
        )
    }
}

private fun DrawScope.drawLayeredCloud(
    center: Offset,
    scale: Float,
    color: Color
) {
    drawCircle(color = color, radius = scale * 0.85f, center = Offset(center.x - scale * 0.78f, center.y + scale * 0.12f))
    drawCircle(color = color, radius = scale * 1.12f, center = center)
    drawCircle(color = color, radius = scale * 0.78f, center = Offset(center.x + scale * 0.88f, center.y + scale * 0.18f))
}

private fun DrawScope.drawArchedLitWindow(
    centerX: Float,
    topY: Float,
    width: Float,
    height: Float,
    windowColor: Color,
    haloColor: Color,
    showHalo: Boolean,
    pathBuffer: Path
) {
    if (showHalo) {
        drawCircle(
            color = haloColor,
            radius = maxOf(width, height) * 1.15f,
            center = Offset(centerX, topY + height * 0.5f)
        )
    }
    val left = centerX - width / 2f
    val path = pathBuffer.apply {
        reset()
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
    drawPath(path, color = windowColor)
}

private fun DrawScope.drawFourPointStar(
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color,
    pathBuffer: Path
) {
    val starPath = pathBuffer.apply {
        reset()
        for (i in 0 until 8) {
            val r = if (i % 2 == 0) radius else radius * 0.32f
            val angle = i * PI / 4.0
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(starPath, color = color)
}

@Composable
private fun CastleShowcaseGrid() {
    val stages = listOf(0.05f, 0.35f, 0.65f, 0.96f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        stages.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { stage ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "${(stage * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMediumEmphasized,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            ProgressiveCastleCanvas(
                                progress = stage,
                                style = CastleBackdropStyle.HERO_SCENIC,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Castle 2.0 Light Stages", showBackground = true, widthDp = 412)
@Composable
private fun ProgressiveCastlePreviewLight() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT) {
        CastleShowcaseGrid()
    }
}

@Preview(name = "Castle 2.0 Dark Stages", showBackground = true, widthDp = 412)
@Composable
private fun ProgressiveCastlePreviewDark() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK) {
        CastleShowcaseGrid()
    }
}
