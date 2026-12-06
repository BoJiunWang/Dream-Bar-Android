package io.github.bojiunwang.dreamprogress.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationEvent
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationMode
import io.github.bojiunwang.dreamprogress.ui.theme.FireworkGold
import io.github.bojiunwang.dreamprogress.ui.theme.expressiveChartPalette
import io.github.bojiunwang.dreamprogress.ui.theme.monoNumericStyle
import io.github.bojiunwang.dreamprogress.ui.theme.semanticColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 檔案層級：UI / Material Design 3 Expressive 分期慶祝彈窗動效（PayoffCelebrationModal）
 * 套用模式：State-Driven Choreographed M3 Expressive Spring Animation
 * 原生 API：Jetpack Compose Animatable + ExpressiveMotionScheme + Canvas 5 群煙火粒子系統
 *
 * 為什麼這樣設計（Why）：
 * 1. 全彈窗遵循 M3 Expressive 物理彈簧動效（defaultSpatial / fastSpatial / defaultEffects），
 *    包含彈窗彈簧進場、Squircle 圖示徽章微旋轉彈跳與 Shape-Morphing 確認按鈕。
 * 2. 進度跑格規則嚴格統一：
 *    - NEW_INSTALLMENT（新增分期）：若已繳期數為 0，進度格以中性軌道色（無填色）依序彈出就位，
 *      絕不誤亮已完成顏色；若建檔時已填寫部分已繳期數，才依統一規則跑到該格。
 *    - SINGLE_PERIOD（單期完成）與 PAID_OFF（全數繳清）：前期「進度格依序點亮」的節奏、顏色
 *      （Primary）與彈簧高度形變完全一致；唯有在 PAID_OFF 最後一格點亮瞬間，所有進度格同步
 *      轉為翡翠綠慶祝色並引爆 5 群彩色煙火。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PayoffCelebrationModal(
    event: CelebrationEvent,
    onDismiss: () -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val paidOffColor = MaterialTheme.semanticColors.paidOff
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val displayBlocks = event.totalPeriods.coerceIn(1, 16)
    val targetLit = when (event.mode) {
        CelebrationMode.PAID_OFF -> displayBlocks
        CelebrationMode.SINGLE_PERIOD -> ((event.paidPeriods.toFloat() / event.totalPeriods.coerceAtLeast(1)) * displayBlocks)
            .toInt()
            .coerceIn(1, displayBlocks)
        CelebrationMode.NEW_INSTALLMENT -> ((event.paidPeriods.toFloat() / event.totalPeriods.coerceAtLeast(1)) * displayBlocks)
            .toInt()
            .coerceIn(0, displayBlocks)
    }

    // 所有模式共用：步驟 1 中性軌道格依序進場（revealedTrackCount），步驟 2 有已繳期數時統一依序上色（currentLit）
    var revealedTrackCount by remember(event) { mutableIntStateOf(0) }
    var currentLit by remember(event) { mutableIntStateOf(0) }
    var paidOffFinaleActive by remember(event) { mutableStateOf(false) }

    val modalScale = remember(event) { Animatable(0.84f) }
    val modalAlpha = remember(event) { Animatable(0f) }
    val iconRotation = remember(event) { Animatable(-14f) }
    val fireworkProgress = remember(event) { Animatable(0f) }

    LaunchedEffect(event) {
        revealedTrackCount = 0
        currentLit = 0
        paidOffFinaleActive = false
        fireworkProgress.snapTo(0f)

        // M3 Expressive 彈窗彈簧進場 + 圖示徽章物理回彈（先等視窗完整跳出就位）
        val alphaJob = launch {
            modalAlpha.snapTo(0f)
            modalAlpha.animateTo(1f, animationSpec = motion.fastEffectsSpec())
        }
        launch {
            modalScale.snapTo(0.84f)
            modalScale.animateTo(1f, animationSpec = motion.defaultSpatialSpec())
        }
        launch {
            iconRotation.snapTo(-14f)
            iconRotation.animateTo(0f, animationSpec = motion.fastSpatialSpec())
        }

        // 等視窗淡入並彈跳穩定後，再開始分期格數動畫
        alphaJob.join()
        delay(320L)

        // 階段一：中性進度格由左至右依序彈入（讓新增分期 0/N 也有 M3 Expressive 節奏感，但保持無色）
        val trackRevealDelay = (320L / displayBlocks.coerceAtLeast(1)).coerceIn(28L, 55L)
        for (i in 1..displayBlocks) {
            revealedTrackCount = i
            delay(trackRevealDelay)
        }

        // 階段二：SINGLE_PERIOD 與 PAID_OFF（及已有已繳期數之項目）執行「完全相同」的逐格上色跑進度動畫
        if (targetLit > 0) {
            delay(180L)
            val fillStepDelay = (760L / displayBlocks.coerceAtLeast(1)).coerceIn(60L, 120L)
            for (i in 1..targetLit) {
                currentLit = i
                delay(fillStepDelay)
            }
        }

        // 階段三：僅在 PAID_OFF 最後一格跑完後，觸發翡翠綠轉色與 5 群彩色煙火大慶祝
        if (event.mode == CelebrationMode.PAID_OFF) {
            delay(140L)
            paidOffFinaleActive = true
            fireworkProgress.animateTo(1f, tween(2100, easing = LinearEasing))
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            // PAID_OFF 終場：5 群彩色煙火爆炸 Canvas 層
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

                    Text(
                        text = when (event.mode) {
                            CelebrationMode.NEW_INSTALLMENT -> stringResource(R.string.celebrate_new_title)
                            CelebrationMode.SINGLE_PERIOD -> stringResource(R.string.celebrate_single_title)
                            CelebrationMode.PAID_OFF -> stringResource(R.string.celebrate_paidoff_title)
                        },
                        style = MaterialTheme.typography.headlineSmall,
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

                    Spacer(modifier = Modifier.height(24.dp))

                    // M3 Expressive 統一進度格動效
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

                    Spacer(modifier = Modifier.height(12.dp))

                    ExpressiveBadge(
                        text = "${event.paidPeriods} / ${event.totalPeriods}  •  NT$${numFmt.format(event.amountPerPeriod)}",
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
                        textStyle = monoNumericStyle(fontSizeSp = 13f, fontWeight = FontWeight.Bold),
                        horizontalPadding = 14.dp,
                        verticalPadding = 6.dp
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    ExpressiveButton(
                        onClick = onDismiss,
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.MEDIUM,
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
}

/**
 * 5 群錯開時間的彩色煙火爆炸動畫（含雙環星芒、動態尾跡與重力下墜）。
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

    val palette = expressiveChartPalette()
    val semantic = MaterialTheme.semanticColors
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

            // 中心爆炸閃光光暈
            if (localT < 0.35f) {
                val flashAlpha = (1f - localT / 0.35f) * 0.45f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = flashAlpha),
                            burst.primaryColor.copy(alpha = flashAlpha * 0.5f),
                            Color.Transparent
                        ),
                        center = origin,
                        radius = maxRadius * 0.65f
                    ),
                    radius = maxRadius * 0.65f,
                    center = origin
                )
            }

            // 放射粒子與拖曳尾跡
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
                    0 -> Color.White
                    1 -> burst.primaryColor
                    else -> burst.secondaryColor
                }

                drawLine(
                    color = particleColor.copy(alpha = alpha * 0.65f),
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
