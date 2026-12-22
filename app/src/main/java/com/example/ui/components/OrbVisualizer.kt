package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OrbVisualizer(
    orbStyle: OrbStyle,
    orbTheme: OrbTheme,
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    amplitude: Float,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
    onClick: (() -> Unit)? = null,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isThinking) 3200 else 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
    val pulse = transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 440 else 1450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val ripplePhase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 1100 else 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple",
    )

    val smoothAmp = animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 75, easing = LinearEasing),
        label = "smoothAmp",
    )

    var burstTrigger by remember { mutableIntStateOf(0) }
    var burstTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(burstTrigger) {
        if (burstTrigger > 0) {
            burstTarget = 1f
            delay(460L)
            burstTarget = 0f
        }
    }
    val burstProgress = animateFloatAsState(
        targetValue = burstTarget,
        animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing),
        label = "burst",
    )

    val (primary, secondary, glow) = when (orbStyle) {
        OrbStyle.RED_HUD -> Triple(Color(0xFFEF4444), Color(0xFFFB923C), Color(0xFFDC2626))
        OrbStyle.FRIDAY -> Triple(Color(0xFFFBBF24), Color(0xFFF59E0B), Color(0xFFD97706))
        OrbStyle.JARVIS -> Triple(Color(0xFFFB923C), Color(0xFFFBBF24), Color(0xFFEA580C))
        OrbStyle.ULTRON -> Triple(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF0284C7))
        else -> Triple(Color(orbTheme.primaryHex), Color(orbTheme.secondaryHex), Color(orbTheme.glowHex))
    }

    // Reusable paths — zero per-frame Path allocations!
    val wavePath = remember { Path() }
    val liquidPath = remember { Path() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .let { m ->
                if (onClick != null) {
                    m.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            burstTrigger++
                            onClick()
                        },
                    )
                } else m
            },
    ) {
        Spacer(
            modifier = Modifier
                .size(size)
                .drawWithCache {
                    val cx = this.size.width / 2f
                    val cy = this.size.height / 2f
                    val center = Offset(cx, cy)
                    val maxR = minOf(cx, cy)
                    val haloBrush = Brush.radialGradient(
                        colors = listOf(glow, secondary.copy(alpha = 0.35f), Color.Transparent),
                        center = center,
                        radius = maxR,
                    )
                    val coreRefR = maxR * 0.62f
                    val coreBrush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.94f),
                            primary.copy(alpha = 0.90f),
                            secondary.copy(alpha = 0.68f),
                            glow.copy(alpha = 0.20f),
                        ),
                        center = Offset(cx - coreRefR * 0.22f, cy - coreRefR * 0.22f),
                        radius = coreRefR * 1.05f,
                    )
                    val stroke2 = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    val stroke25 = Stroke(width = 2.5.dp.toPx())
                    val stroke3 = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    val stroke35 = Stroke(width = 3.5.dp.toPx())
                    val stroke4 = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Butt)
                    val waveAmp1Base = 3.dp.toPx()
                    val waveAmp1Var = 11.dp.toPx()
                    val waveAmp2Base = 2.dp.toPx()
                    val waveAmp2Var = 6.dp.toPx()
                    val liquidBase = 6.dp.toPx()
                    val liquidVar = 10.dp.toPx()
                    val dotLineWidth = 2.5.dp.toPx()
                    val dotActiveR = 3.4.dp.toPx()
                    val dotIdleR = 2.2.dp.toPx()
                    val twoPi = (2f * PI).toFloat()

                    onDrawBehind {
                        val ph = phase.value
                        val pul = pulse.value
                        val rp = ripplePhase.value
                        val amp = smoothAmp.value
                        val burst = burstProgress.value

                        val activeEnergy = (amp * 0.55f) +
                            (if (isSpeaking) 0.32f else if (isListening) 0.24f else if (isThinking) 0.18f else 0.05f)
                        val baseR = maxR * 0.58f * (pul + activeEnergy * 0.16f)

                        // Outer ambient halo
                        drawCircle(
                            brush = haloBrush,
                            radius = maxR,
                            center = center,
                            alpha = (0.34f + activeEnergy * 0.26f).coerceAtMost(0.75f),
                        )

                        // Expanding voice / breathing soundwave ripples
                        if (isSpeaking || isListening || isThinking) {
                            for (rIdx in 0..1) {
                                val p = (rp + rIdx * 0.5f) % 1f
                                val ringR = baseR * (0.95f + p * 0.65f)
                                val alpha = (1f - p) * (if (isSpeaking) 0.42f else 0.24f)
                                drawCircle(
                                    color = if (rIdx == 0) primary else secondary,
                                    radius = ringR,
                                    center = center,
                                    style = Stroke(width = (2.2f * (1f - p * 0.5f)).dp.toPx()),
                                    alpha = alpha,
                                )
                            }
                        }

                        // Tap shockwave burst
                        if (burst > 0.01f && burst < 0.99f) {
                            val bR = baseR * (0.85f + burst * 0.9f)
                            drawCircle(
                                color = Color(0xFFBA841D),
                                radius = bR,
                                center = center,
                                style = stroke35,
                                alpha = (1f - burst) * 0.72f,
                            )
                        }

                        // Harmonic speaking wave ring synced to voice amplitude
                        if (isSpeaking || amp > 0.08f) {
                            wavePath.reset()
                            val pts = 56
                            val a1 = waveAmp1Base + amp * waveAmp1Var
                            val a2 = waveAmp2Base + amp * waveAmp2Var
                            for (s in 0..pts) {
                                val a = s * twoPi / pts
                                val harmonic = sin(a * 6f + ph * 0.12f) * a1 + cos(a * 3f - ph * 0.08f) * a2
                                val rad = baseR * 0.92f + harmonic
                                val wx = cx + cos(a) * rad
                                val wy = cy + sin(a) * rad
                                if (s == 0) wavePath.moveTo(wx, wy) else wavePath.lineTo(wx, wy)
                            }
                            wavePath.close()
                            drawPath(path = wavePath, color = primary, style = stroke2, alpha = 0.58f)
                        }

                        // Style-specific HUD / geometric rings
                        when (orbStyle) {
                            OrbStyle.MAYA_2047, OrbStyle.PULSE_REACTOR -> {
                                val outerR = baseR * 1.24f
                                val outerTopLeft = Offset(cx - outerR, cy - outerR)
                                val outerSize = Size(outerR * 2f, outerR * 2f)
                                rotate(ph, pivot = center) {
                                    drawArc(
                                        color = primary,
                                        startAngle = 0f,
                                        sweepAngle = 115f,
                                        useCenter = false,
                                        topLeft = outerTopLeft,
                                        size = outerSize,
                                        style = stroke3,
                                        alpha = 0.78f,
                                    )
                                    drawArc(
                                        color = secondary,
                                        startAngle = 180f,
                                        sweepAngle = 115f,
                                        useCenter = false,
                                        topLeft = outerTopLeft,
                                        size = outerSize,
                                        style = stroke3,
                                        alpha = 0.7f,
                                    )
                                }
                                val innerR = baseR * 1.07f
                                val innerTopLeft = Offset(cx - innerR, cy - innerR)
                                val innerSize = Size(innerR * 2f, innerR * 2f)
                                rotate(-ph * 1.45f, pivot = center) {
                                    for (i in 0 until 6) {
                                        drawArc(
                                            color = primary,
                                            startAngle = i * 60f,
                                            sweepAngle = 36f,
                                            useCenter = false,
                                            topLeft = innerTopLeft,
                                            size = innerSize,
                                            style = stroke2,
                                            alpha = if (i % 2 == 0) 0.55f else 0.24f,
                                        )
                                    }
                                }
                            }

                            OrbStyle.JARVIS, OrbStyle.FRIDAY, OrbStyle.RED_HUD -> {
                                val outerR = baseR * 1.26f
                                val outerTopLeft = Offset(cx - outerR, cy - outerR)
                                val outerSize = Size(outerR * 2f, outerR * 2f)
                                rotate(ph * 0.9f, pivot = center) {
                                    for (i in 0 until 12) {
                                        drawArc(
                                            color = primary,
                                            startAngle = i * 30f,
                                            sweepAngle = 16f,
                                            useCenter = false,
                                            topLeft = outerTopLeft,
                                            size = outerSize,
                                            style = stroke4,
                                            alpha = if (i % 3 == 0) 0.85f else 0.28f,
                                        )
                                    }
                                }
                                val innerR = baseR * 1.05f
                                rotate(-ph * 1.5f, pivot = center) {
                                    drawArc(
                                        color = secondary,
                                        startAngle = 20f,
                                        sweepAngle = 240f,
                                        useCenter = false,
                                        topLeft = Offset(cx - innerR, cy - innerR),
                                        size = Size(innerR * 2f, innerR * 2f),
                                        style = stroke2,
                                        alpha = 0.7f,
                                    )
                                }
                            }

                            OrbStyle.ULTRON -> {
                                val shards = 8
                                val rOut = baseR * (1.28f + activeEnergy * 0.15f)
                                val rIn = baseR * 0.86f
                                for (i in 0 until shards) {
                                    val angleRad = ((i * 360f / shards) + ph) * PI / 180.0
                                    val p1 = Offset(cx + (cos(angleRad) * rIn).toFloat(), cy + (sin(angleRad) * rIn).toFloat())
                                    val p2 = Offset(cx + (cos(angleRad + 0.16) * rOut).toFloat(), cy + (sin(angleRad + 0.16) * rOut).toFloat())
                                    drawLine(primary, p1, p2, strokeWidth = dotLineWidth, cap = StrokeCap.Round, alpha = 0.78f)
                                }
                            }

                            OrbStyle.LIQUID_CORE, OrbStyle.NOVA_3D -> {
                                liquidPath.reset()
                                val steps = 44
                                val lAmp = liquidBase + activeEnergy * liquidVar
                                for (s in 0..steps) {
                                    val a = s * twoPi / steps
                                    val rad = baseR * 1.08f + sin(a * 4f + ph * 0.08f) * lAmp
                                    val x = cx + cos(a) * rad
                                    val y = cy + sin(a) * rad
                                    if (s == 0) liquidPath.moveTo(x, y) else liquidPath.lineTo(x, y)
                                }
                                liquidPath.close()
                                drawPath(liquidPath, color = primary, style = stroke25, alpha = 0.55f)
                            }
                        }

                        // Inner glowing glass core
                        drawCircle(
                            brush = coreBrush,
                            radius = baseR * 0.76f,
                            center = center,
                        )

                        // Orbiting energy particles
                        val dotR = if (isListening || isSpeaking) dotActiveR else dotIdleR
                        val orbitR = baseR * 1.15f
                        for (i in 0 until 8) {
                            val angle = ((ph * 1.3f) + i * 45f) * PI / 180.0
                            val dx = cx + (cos(angle) * orbitR).toFloat()
                            val dy = cy + (sin(angle) * orbitR).toFloat()
                            drawCircle(
                                color = if (i % 2 == 0) primary else secondary,
                                radius = dotR,
                                center = Offset(dx, dy),
                            )
                        }
                    }
                },
        )
    }
}
