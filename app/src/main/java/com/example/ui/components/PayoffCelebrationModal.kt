package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.CelebrationEvent
import com.example.domain.model.CelebrationMode
import com.example.ui.theme.ChartPalette
import com.example.ui.theme.StatusPaidOffLight
import com.example.ui.theme.monoNumericStyle
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 檔案層級：UI / 分期慶祝彈窗動效元件（PayoffCelebrationModal）
 * 套用模式：State-Driven Animation Composable
 * 原生 API：Jetpack Compose Animatable + Canvas 物理粒子煙火系統
 *
 * 為什麼這樣設計（Why）：
 * 完整支援 3 種慶祝模式：
 * 1. NEW_INSTALLMENT（新增分期）
 * 2. SINGLE_PERIOD（單期完成推進）
 * 3. PAID_OFF（全數繳清）
 * 共用「進度格依序點亮」開場動效；當 PAID_OFF 模式最後一格點亮後，
 * 立即觸發 5 群彩色煙火爆炸動畫，並同步淡入完整點亮的慶祝進度格。
 */
@Composable
fun PayoffCelebrationModal(
    event: CelebrationEvent,
    onDismiss: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val displayBlocks = event.totalPeriods.coerceIn(1, 16)
    val targetLit = if (event.mode == CelebrationMode.PAID_OFF) {
        displayBlocks
    } else {
        ((event.paidPeriods.toFloat() / event.totalPeriods.coerceAtLeast(1)) * displayBlocks)
            .toInt()
            .coerceIn(if (event.mode == CelebrationMode.NEW_INSTALLMENT) 0 else 1, displayBlocks)
    }

    var currentLit by remember(event) { mutableIntStateOf(0) }
    val fireworkProgress = remember(event) { Animatable(0f) }
    val paidOffFadeIn = remember(event) { Animatable(if (event.mode == CelebrationMode.PAID_OFF) 0f else 1f) }

    LaunchedEffect(event) {
        currentLit = 0
        fireworkProgress.snapTo(0f)
        val stepDelay = (520L / displayBlocks.coerceAtLeast(1)).coerceIn(30L, 90L)
        for (i in 1..targetLit) {
            delay(stepDelay)
            currentLit = i
        }
        if (event.mode == CelebrationMode.PAID_OFF) {
            // 最後一格點亮後觸發 5 群彩色煙火與完整進度淡入
            paidOffFadeIn.animateTo(1f, tween(350))
            fireworkProgress.animateTo(1f, tween(1600, easing = LinearEasing))
        }
    }

    val iconScale by animateFloatAsState(
        targetValue = if (currentLit >= targetLit) 1f else 0.72f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "celebration_icon_scale"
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
            // PAID_OFF 模式：5 群彩色煙火爆炸 Canvas 層
            if (event.mode == CelebrationMode.PAID_OFF && fireworkProgress.value > 0f) {
                FiveBurstFireworksCanvas(
                    progress = fireworkProgress.value,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("celebration_modal")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val accent = when (event.mode) {
                        CelebrationMode.PAID_OFF -> StatusPaidOffLight
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val icon = when (event.mode) {
                        CelebrationMode.NEW_INSTALLMENT -> Icons.Default.CreditScore
                        CelebrationMode.SINGLE_PERIOD -> Icons.Default.CheckCircle
                        CelebrationMode.PAID_OFF -> Icons.Default.Celebration
                    }

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .scale(iconScale)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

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

                    Spacer(modifier = Modifier.height(20.dp))

                    // 共用進度格依序點亮動畫
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (event.mode == CelebrationMode.PAID_OFF) (0.4f + 0.6f * paidOffFadeIn.value) else 1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (index in 1..displayBlocks) {
                            val isLit = index <= currentLit
                            val scaleY by animateFloatAsState(
                                targetValue = if (isLit) 1f else 0.7f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                label = "block_scale_$index"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((16 * scaleY).dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (isLit) accent
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "${event.paidPeriods} / ${event.totalPeriods}  •  NT$${numFmt.format(event.amountPerPeriod)}",
                        style = monoNumericStyle(fontSizeSp = 13f, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("celebration_dismiss_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(stringResource(R.string.celebrate_btn))
                    }
                }
            }
        }
    }
}

/**
 * 5 群錯開時間的彩色煙火爆炸動畫（模擬放射初速與重力下墜）。
 */
@Composable
private fun FiveBurstFireworksCanvas(
    progress: Float,
    modifier: Modifier = Modifier
) {
    data class BurstSpec(val cxRatio: Float, val cyRatio: Float, val startOffset: Float, val color: Color)

    val bursts = remember {
        listOf(
            BurstSpec(0.18f, 0.24f, 0.00f, ChartPalette[1]),
            BurstSpec(0.82f, 0.22f, 0.12f, ChartPalette[3]),
            BurstSpec(0.50f, 0.14f, 0.22f, StatusPaidOffLight),
            BurstSpec(0.22f, 0.78f, 0.30f, ChartPalette[6]),
            BurstSpec(0.78f, 0.76f, 0.40f, ChartPalette[5])
        )
    }

    Canvas(modifier = modifier) {
        val particlesPerBurst = 18
        bursts.forEach { burst ->
            val localT = ((progress - burst.startOffset) / 0.62f).coerceIn(0f, 1f)
            if (localT <= 0f || localT >= 1f) return@forEach

            val origin = Offset(size.width * burst.cxRatio, size.height * burst.cyRatio)
            val maxRadius = minOf(size.width, size.height) * 0.24f
            val alpha = (1f - localT).coerceIn(0f, 1f)
            val eased = 1f - (1f - localT) * (1f - localT)

            for (i in 0 until particlesPerBurst) {
                val angle = (2.0 * PI * i / particlesPerBurst) + (burst.startOffset * 3.0)
                val speedFactor = if (i % 2 == 0) 1f else 0.68f
                val dist = maxRadius * eased * speedFactor
                val gravity = 46f * localT * localT
                val px = origin.x + (cos(angle) * dist).toFloat()
                val py = origin.y + (sin(angle) * dist).toFloat() + gravity
                val particleColor = if (i % 3 == 0) Color.White else burst.color

                drawCircle(
                    color = particleColor.copy(alpha = alpha),
                    radius = (5.5f * (1f - localT * 0.5f)).dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }
    }
}
