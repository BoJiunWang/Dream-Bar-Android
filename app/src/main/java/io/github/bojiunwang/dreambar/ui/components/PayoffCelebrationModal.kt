package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.CelebrationEvent
import io.github.bojiunwang.dreambar.domain.model.CelebrationMode
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.FireworkGold
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.LocalIsDarkTheme
import io.github.bojiunwang.dreambar.ui.theme.expressiveChartPalette
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 檔案層級：UI / Material Design 3 Expressive 分期／築巢慶祝彈窗動效（PayoffCelebrationModal）
 * 套用模式：State-Driven Choreographed M3 Expressive Spring Animation + Split `*Content` Previewability
 * 原生 API：Jetpack Compose Animatable + MotionScheme.expressive() + CircularWavyProgressIndicator + HapticFeedbackType
 *
 * 為什麼這樣設計（Why）：
 * 1. **拆離無 Window 內層 `PayoffCelebrationModalContent`**：配合 `android preview render`（layoutlib
 *    無法合成獨立 `Dialog` Window），由正式 `Dialog` 與多語系／深淺色 `@Preview` 共用同一份畫面。
 * 2. **點擊任意處快轉 + 節奏式觸覺回饋 + 減少動態支援**：避免使用者連續記帳時被迫等滿 3 秒；
 *    系統停用動畫時直接呈現最終靜態狀態。
 * 3. **智慧混合進度視覺**：16 期以下保留物理彈跳跑格；超過 16 期（如 24/36 期分期或 360 期房貸）
 *    自動切換為 M3E `CircularWavyProgressIndicator` + `ExpressiveLinearProgressBar`；築巢房貸事件
 *    更內嵌 `ProgressiveCastleCanvas` 動態演出城堡生長。
 */
@Composable
fun PayoffCelebrationModal(
    event: CelebrationEvent,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        PayoffCelebrationModalContent(
            event = event,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PayoffCelebrationModalContent(
    event: CelebrationEvent,
    onDismiss: () -> Unit,
    startCompletedForPreview: Boolean = false
) {
    val motion = MaterialTheme.motionScheme
    val reducedMotion = MaterialTheme.reducedMotion
    val haptic = LocalHapticFeedback.current
    val paidOffColor = MaterialTheme.semanticColors.paidOff
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val useCompactHybrid = event.totalPeriods > 16
    val displayBlocks = event.totalPeriods.coerceIn(1, 16)
    val rawRatio = (event.paidPeriods.toFloat() / event.totalPeriods.coerceAtLeast(1)).coerceIn(0f, 1f)
    val targetLit = when (event.mode) {
        CelebrationMode.PAID_OFF -> displayBlocks
        CelebrationMode.SINGLE_PERIOD -> (rawRatio * displayBlocks).toInt().coerceIn(1, displayBlocks)
        CelebrationMode.NEW_INSTALLMENT -> (rawRatio * displayBlocks).toInt().coerceIn(0, displayBlocks)
    }
    val initialCastleProgress = (event.beforeProgress ?: 0f).coerceIn(0f, 1f)
    val targetCastleProgress = (event.afterProgress ?: rawRatio).coerceIn(0f, 1f)

    var skipRequested by remember(event) { mutableStateOf(startCompletedForPreview || reducedMotion) }
    var revealedTrackCount by remember(event) { mutableIntStateOf(if (skipRequested) displayBlocks else 0) }
    var currentLit by remember(event) { mutableIntStateOf(if (skipRequested) targetLit else 0) }
    var paidOffFinaleActive by remember(event) { mutableStateOf(skipRequested && event.mode == CelebrationMode.PAID_OFF) }
    var displayedCastleProgress by remember(event) {
        mutableFloatStateOf(if (skipRequested) targetCastleProgress else initialCastleProgress)
    }

    val modalScale = remember(event) { Animatable(if (skipRequested) 1f else 0.84f) }
    val modalAlpha = remember(event) { Animatable(if (skipRequested) 1f else 0f) }
    val iconRotation = remember(event) { Animatable(if (skipRequested) 0f else -14f) }
    val fireworkProgress = remember(event) { Animatable(0f) }
    val hybridRingProgress = remember(event) { Animatable(if (skipRequested) rawRatio else 0f) }

    LaunchedEffect(event, skipRequested) {
        if (skipRequested) {
            modalScale.snapTo(1f)
            modalAlpha.snapTo(1f)
            iconRotation.snapTo(0f)
            revealedTrackCount = displayBlocks
            currentLit = targetLit
            displayedCastleProgress = targetCastleProgress
            hybridRingProgress.snapTo(rawRatio)
            if (event.mode == CelebrationMode.PAID_OFF) {
                paidOffFinaleActive = true
                if (!reducedMotion && !startCompletedForPreview) {
                    fireworkProgress.snapTo(0.35f)
                    fireworkProgress.animateTo(1f, tween(1100, easing = LinearEasing))
                }
            }
            return@LaunchedEffect
        }

        revealedTrackCount = 0
        currentLit = 0
        paidOffFinaleActive = false
        displayedCastleProgress = initialCastleProgress
        fireworkProgress.snapTo(0f)
        hybridRingProgress.snapTo(0f)

        val alphaJob = launch {
            modalAlpha.animateTo(1f, animationSpec = motion.fastEffectsSpec())
        }
        launch {
            modalScale.animateTo(1f, animationSpec = motion.defaultSpatialSpec())
        }
        launch {
            iconRotation.animateTo(0f, animationSpec = motion.fastSpatialSpec())
        }

        alphaJob.join()
        delay(220L)

        // 築巢城堡事件同步演出城堡升高
        if (event.isCastleTheme) {
            displayedCastleProgress = targetCastleProgress
        }

        if (useCompactHybrid) {
            revealedTrackCount = displayBlocks
            currentLit = targetLit
            hybridRingProgress.animateTo(rawRatio, animationSpec = motion.slowSpatialSpec())
        } else {
            val trackRevealDelay = (280L / displayBlocks.coerceAtLeast(1)).coerceIn(24L, 50L)
            for (i in 1..displayBlocks) {
                revealedTrackCount = i
                delay(trackRevealDelay)
            }
            if (targetLit > 0) {
                delay(140L)
                val fillStepDelay = (640L / displayBlocks.coerceAtLeast(1)).coerceIn(55L, 110L)
                for (i in 1..targetLit) {
                    currentLit = i
                    if (i == targetLit || i % 2 == 1) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    }
                    delay(fillStepDelay)
                }
            }
        }

        if (event.mode == CelebrationMode.PAID_OFF) {
            delay(120L)
            paidOffFinaleActive = true
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            fireworkProgress.animateTo(1f, tween(2100, easing = LinearEasing))
        } else if (targetLit > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }

    val iconScale by animateFloatAsState(
        targetValue = if (paidOffFinaleActive) 1.12f else if (revealedTrackCount > 0) 1f else 0.72f,
        animationSpec = motion.fastSpatialSpec(),
        label = "celebration_icon_scale"
    )
    val badgeCornerRadius by animateDpAsState(
        targetValue = if (paidOffFinaleActive) 38.dp else 24.dp,
        animationSpec = motion.defaultSpatialSpec(),
        label = "celebration_badge_morph"
    )
    val badgeContainerColor by animateColorAsState(
        targetValue = when {
            paidOffFinaleActive -> MaterialTheme.semanticColors.paidOffContainer
            event.mode == CelebrationMode.NEW_INSTALLMENT -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = motion.defaultEffectsSpec(),
        label = "celebration_badge_bg"
    )
    val badgeIconTint by animateColorAsState(
        targetValue = when {
            paidOffFinaleActive -> MaterialTheme.semanticColors.onPaidOffContainer
            event.mode == CelebrationMode.NEW_INSTALLMENT -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = motion.defaultEffectsSpec(),
        label = "celebration_badge_tint"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!skipRequested) skipRequested = true }
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        // PAID_OFF 終場：主題自適應 5 群煙火＋彩帶粒子層
        if (event.mode == CelebrationMode.PAID_OFF && fireworkProgress.value > 0f) {
            FiveBurstFireworksCanvas(
                progress = fireworkProgress.value,
                modifier = Modifier.fillMaxSize()
            )
        }

        ExpressiveDialogSurface(
            shadowElevation = 12.dp,
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier
                .graphicsLayer {
                    scaleX = modalScale.value
                    scaleY = modalScale.value
                    alpha = modalAlpha.value
                }
                .testTag("celebration_modal")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (event.isCastleTheme) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        ProgressiveCastleCanvas(
                            progress = displayedCastleProgress,
                            style = CastleBackdropStyle.HERO_SCENIC,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                } else {
                    val icon = when (event.mode) {
                        CelebrationMode.NEW_INSTALLMENT -> Icons.Default.CreditScore
                        CelebrationMode.SINGLE_PERIOD -> Icons.Default.CheckCircle
                        CelebrationMode.PAID_OFF -> Icons.Default.Celebration
                    }

                    // M3 Expressive Squircle 形變圖示徽章
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                                rotationZ = iconRotation.value
                            }
                            .clip(RoundedCornerShape(badgeCornerRadius))
                            .background(badgeContainerColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = badgeIconTint,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }

                Text(
                    text = when (event.mode) {
                        CelebrationMode.NEW_INSTALLMENT -> stringResource(R.string.celebrate_new_title)
                        CelebrationMode.SINGLE_PERIOD -> stringResource(R.string.celebrate_single_title)
                        CelebrationMode.PAID_OFF -> stringResource(R.string.celebrate_paidoff_title)
                    },
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = when (event.mode) {
                        CelebrationMode.NEW_INSTALLMENT -> stringResource(
                            R.string.celebrate_new_sub,
                            event.itemName,
                            event.bankName
                        )
                        CelebrationMode.SINGLE_PERIOD -> stringResource(
                            R.string.celebrate_single_sub,
                            event.itemName,
                            event.paidPeriods,
                            event.totalPeriods
                        )
                        CelebrationMode.PAID_OFF -> stringResource(
                            R.string.celebrate_paidoff_sub,
                            event.itemName,
                            numFmt.format(event.totalAmount)
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // 智慧混合進度顯示：≤16 期用物理彈跳跑格；>16 期改用 M3E 波浪進度環＋長條保留粒度
                if (useCompactHybrid) {
                    val ringColor = if (paidOffFinaleActive) paidOffColor else MaterialTheme.colorScheme.primary
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(72.dp)
                    ) {
                        CircularWavyProgressIndicator(
                            progress = { hybridRingProgress.value },
                            color = ringColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            amplitude = { p ->
                                if (reducedMotion || p <= 0.001f || p >= 0.999f) 0f
                                else WavyProgressIndicatorDefaults.indicatorAmplitude(p)
                            },
                            waveSpeed = if (reducedMotion) 0.dp else WavyProgressIndicatorDefaults.CircularWavelength,
                            modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            text = "${(hybridRingProgress.value * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                            color = ringColor
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ExpressiveLinearProgressBar(
                        progress = hybridRingProgress.value,
                        activeColor = ringColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        animate = false
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (index in 1..displayBlocks) {
                            val isRevealed = index <= revealedTrackCount
                            val isLit = index <= currentLit
                            val isNewestPop = isLit && index == currentLit

                            val blockHeight by animateDpAsState(
                                targetValue = when {
                                    !isRevealed -> 4.dp
                                    paidOffFinaleActive -> 18.dp
                                    isNewestPop -> 22.dp
                                    isLit -> 17.dp
                                    else -> 11.dp
                                },
                                animationSpec = motion.fastSpatialSpec(),
                                label = "block_h_$index"
                            )
                            val blockCorner by animateDpAsState(
                                targetValue = when {
                                    paidOffFinaleActive -> 9.dp
                                    isLit -> 8.dp
                                    else -> 5.dp
                                },
                                animationSpec = motion.fastSpatialSpec(),
                                label = "block_r_$index"
                            )
                            val unlitBlockColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
                            val blockColor by animateColorAsState(
                                targetValue = when {
                                    paidOffFinaleActive -> paidOffColor
                                    isLit -> MaterialTheme.colorScheme.primary
                                    else -> unlitBlockColor
                                },
                                animationSpec = motion.defaultEffectsSpec(),
                                label = "block_c_$index"
                            )
                            val blockAlpha by animateFloatAsState(
                                targetValue = if (isRevealed) 1f else 0f,
                                animationSpec = motion.fastEffectsSpec(),
                                label = "block_a_$index"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(blockHeight)
                                    .graphicsLayer { alpha = blockAlpha }
                                    .clip(RoundedCornerShape(blockCorner))
                                    .background(blockColor)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                ExpressiveBadge(
                    text = "${event.paidPeriods} / ${event.totalPeriods}  •  NT$${numFmt.format(event.amountPerPeriod)}",
                    leadingIcon = if (event.isCastleTheme) Icons.Default.HomeWork else null,
                    containerColor = if (paidOffFinaleActive) {
                        MaterialTheme.semanticColors.paidOffContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (paidOffFinaleActive) {
                        MaterialTheme.semanticColors.onPaidOffContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textStyle = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                    horizontalPadding = 14.dp,
                    verticalPadding = 6.dp
                )

                Spacer(modifier = Modifier.height(22.dp))

                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("celebration_dismiss_button")
                ) {
                    Text(
                        stringResource(
                            if (event.mode == CelebrationMode.NEW_INSTALLMENT) {
                                R.string.celebrate_btn_new
                            } else {
                                R.string.celebrate_btn
                            }
                        )
                    )
                }
            }
        }
    }
}

/**
 * 5 群錯開時間的彩色煙火爆炸動畫（深淺色自適應對比，淺色避免純白粒子泛白消失）。
 */
@Composable
private fun FiveBurstFireworksCanvas(
    progress: Float,
    modifier: Modifier = Modifier
) {
    data class BurstSpec(
        val cxRatio: Float,
        val cyRatio: Float,
        val startOffset: Float,
        val primaryColor: Color,
        val secondaryColor: Color
    )

    val isDark = LocalIsDarkTheme.current
    val palette = expressiveChartPalette()
    val semantic = MaterialTheme.semanticColors
    val sparkHighlight = if (isDark) Color(0xFFFFF8E1) else FireworkGold
    val bursts = remember(palette, semantic) {
        listOf(
            BurstSpec(0.18f, 0.20f, 0.00f, palette[1], semantic.almostDone),
            BurstSpec(0.82f, 0.18f, 0.11f, palette[3], palette[0]),
            BurstSpec(0.50f, 0.12f, 0.20f, semantic.paidOff, FireworkGold),
            BurstSpec(0.20f, 0.80f, 0.28f, palette[2], palette[4]),
            BurstSpec(0.80f, 0.78f, 0.36f, palette[5], palette[6])
        )
    }

    Canvas(modifier = modifier) {
        val particlesPerBurst = 22
        bursts.forEach { burst ->
            val localT = ((progress - burst.startOffset) / 0.58f).coerceIn(0f, 1f)
            if (localT <= 0f || localT >= 1f) return@forEach

            val origin = Offset(size.width * burst.cxRatio, size.height * burst.cyRatio)
            val maxRadius = minOf(size.width, size.height) * 0.27f
            val alpha = (1f - localT * localT).coerceIn(0f, 1f)
            val eased = 1f - (1f - localT) * (1f - localT) * (1f - localT)
            val tailT = (localT - 0.12f).coerceAtLeast(0f)
            val tailEased = 1f - (1f - tailT) * (1f - tailT) * (1f - tailT)

            if (localT < 0.35f) {
                val flashAlpha = (1f - localT / 0.35f) * (if (isDark) 0.45f else 0.30f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            sparkHighlight.copy(alpha = flashAlpha),
                            burst.primaryColor.copy(alpha = flashAlpha * 0.55f),
                            Color.Transparent
                        ),
                        center = origin,
                        radius = maxRadius * 0.65f
                    ),
                    radius = maxRadius * 0.65f,
                    center = origin
                )
            }

            for (i in 0 until particlesPerBurst) {
                val angle = (2.0 * PI * i / particlesPerBurst) + (burst.startOffset * 2.5)
                val ringFactor = if (i % 2 == 0) 1f else 0.64f
                val gravity = 58f * localT * localT
                val tailGravity = 58f * tailT * tailT

                val dist = maxRadius * eased * ringFactor
                val tailDist = maxRadius * tailEased * ringFactor

                val head = Offset(
                    origin.x + (cos(angle) * dist).toFloat(),
                    origin.y + (sin(angle) * dist).toFloat() + gravity
                )
                val tail = Offset(
                    origin.x + (cos(angle) * tailDist).toFloat(),
                    origin.y + (sin(angle) * tailDist).toFloat() + tailGravity
                )

                val particleColor = when (i % 3) {
                    0 -> sparkHighlight
                    1 -> burst.primaryColor
                    else -> burst.secondaryColor
                }

                drawLine(
                    color = particleColor.copy(alpha = alpha * 0.68f),
                    start = tail,
                    end = head,
                    strokeWidth = (3.2f * (1f - localT * 0.4f)).dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = particleColor.copy(alpha = alpha),
                    radius = (4.8f * (1f - localT * 0.45f)).dp.toPx(),
                    center = head
                )
            }
        }
    }
}

@Preview(name = "Celebration Paid Off ZH", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 720)
@Composable
private fun PayoffCelebrationPreviewPaidOffZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT) {
        PayoffCelebrationModalContent(
            event = CelebrationEvent(
                mode = CelebrationMode.PAID_OFF,
                itemName = "MacBook Air",
                bankName = "玉山銀行",
                totalPeriods = 12,
                paidPeriods = 12,
                amountPerPeriod = 3_000L,
                totalAmount = 36_000L
            ),
            onDismiss = {},
            startCompletedForPreview = true
        )
    }
}

@Preview(name = "Celebration Castle Dark ZH", locale = "zh-rTW", showBackground = true, widthDp = 412, heightDp = 720)
@Composable
private fun PayoffCelebrationPreviewCastleDarkZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK) {
        PayoffCelebrationModalContent(
            event = CelebrationEvent(
                mode = CelebrationMode.SINGLE_PERIOD,
                itemName = "陽光小窩房貸",
                bankName = "國泰世華",
                totalPeriods = 360,
                paidPeriods = 148,
                amountPerPeriod = 50_000L,
                totalAmount = 10_000_000L,
                isCastleTheme = true,
                beforeProgress = 0.42f,
                afterProgress = 0.68f
            ),
            onDismiss = {},
            startCompletedForPreview = true
        )
    }
}

@Preview(name = "Celebration 24p Hybrid EN", locale = "en", showBackground = true, widthDp = 412, heightDp = 720)
@Composable
private fun PayoffCelebrationPreviewHybridEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT) {
        PayoffCelebrationModalContent(
            event = CelebrationEvent(
                mode = CelebrationMode.SINGLE_PERIOD,
                itemName = "Camera Lens",
                bankName = "ESUN Bank",
                totalPeriods = 24,
                paidPeriods = 15,
                amountPerPeriod = 1_500L,
                totalAmount = 36_000L
            ),
            onDismiss = {},
            startCompletedForPreview = true
        )
    }
}
