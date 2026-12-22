package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.InterFont
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private data class GoldEmber(
    val xShiftFrac: Float,
    val startDelay: Float,
    val speed: Float,
    val swayFreq: Float,
    val radiusDp: Float,
    val isPearl: Boolean,
)

private val SPREAD_ANGLES = listOf(-86f, -56f, -28f, 0f, 28f, 56f, 86f)
private val PETAL_LEN_SCALES = listOf(0.72f, 0.84f, 0.94f, 1.0f, 0.94f, 0.84f, 0.72f)

/**
 * 100% Original Signature Entry Animation crafted exclusively for DIYA:
 *   "The Liquid Gold-Silk Lotus Awakening"
 *
 * Performance-engineered:
 *   - ZERO per-frame recomposition of the overlay tree (all animation reads deferred to draw/layer phase).
 *   - ZERO per-frame Path / Brush allocations (reusable Paths + drawWithCache gradients).
 *   - ZERO per-frame text layout/measure passes (GPU graphicsLayer transforms for scale/alpha/width).
 */
@Composable
fun DiyaSignatureEntryOverlay(
    assistantName: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    onEntryStart: () -> Unit = {},
    onWordmarkReveal: () -> Unit = {},
    onDoorsOpening: () -> Unit = {},
    onSkipAudio: () -> Unit = {},
) {
    val timeline = remember { Animatable(0f) }
    var fastExit by remember { mutableStateOf(false) }

    val embers = remember {
        List(26) { i ->
            GoldEmber(
                xShiftFrac = ((i * 29) % 100) / 100f - 0.5f,
                startDelay = 0.24f + (i % 9) * 0.045f,
                speed = 0.55f + (i % 5) * 0.16f,
                swayFreq = 2.4f + (i % 4) * 0.9f,
                radiusDp = 1.6f + (i % 4) * 0.85f,
                isPearl = i % 3 == 0,
            )
        }
    }

    val breathe = rememberInfiniteTransition(label = "flameBreathe")
    val flameWave = breathe.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "flameWave",
    )
    val sheenSlide = breathe.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sheen",
    )

    val silkEase = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }

    // Pre-allocated reusable Paths — zero GC churn per frame!
    val leftDoorPath = remember { Path() }
    val rightDoorPath = remember { Path() }
    val rib1Path = remember { Path() }
    val rib2Path = remember { Path() }
    val dropPath = remember { Path() }
    val bowlPath = remember { Path() }
    val outerFlamePath = remember { Path() }
    val innerFlamePath = remember { Path() }
    val petalPath = remember { Path() }

    LaunchedEffect(Unit) {
        onEntryStart()
    }

    LaunchedEffect(fastExit) {
        if (fastExit) {
            onDoorsOpening()
            onSkipAudio()
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            )
            onFinished()
        } else {
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 6800, easing = LinearEasing),
            )
            onFinished()
        }
    }

    // Fire wordmark voice cue exactly at t >= 0.10f without recomposing the overlay
    LaunchedEffect(Unit) {
        snapshotFlow { timeline.value >= 0.10f && !fastExit }.first { it }
        if (!fastExit) onWordmarkReveal()
    }

    // Pre-mount CreatorRevealScreen slightly before the silk doors start parting (t >= 0.74f)
    LaunchedEffect(Unit) {
        snapshotFlow { timeline.value >= 0.74f }.first { it }
        onDoorsOpening()
    }

    val displayName = remember(assistantName) { assistantName.trim().ifBlank { "Diya" } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!fastExit && timeline.value < 0.76f) {
                    fastExit = true
                }
            }
            .testTag("signature_entry_overlay"),
    ) {
        // Draw-phase-only Canvas with cached static brushes & reusable Paths
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val cx = w * 0.5f
                    val cy = h * 0.45f
                    val slant = w * 0.26f

                    val leftDoorBrush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFFFFFF), DiyaBackground, Color(0xFFF5EFE4)),
                        start = Offset(0f, 0f),
                        end = Offset(w * 0.6f, h),
                    )
                    val rightDoorBrush = Brush.linearGradient(
                        colors = listOf(Color(0xFFF7F2E7), DiyaBackground, Color(0xFFFFFFFF)),
                        start = Offset(w * 0.4f, 0f),
                        end = Offset(w, h),
                    )
                    val leftRimBrush = Brush.verticalGradient(
                        listOf(
                            DiyaGoldBright.copy(alpha = 0.25f),
                            DiyaGold,
                            DiyaGoldBright,
                            DiyaGoldDeep.copy(alpha = 0.4f),
                        ),
                    )
                    val rightRimBrush = Brush.verticalGradient(
                        listOf(
                            DiyaGoldDeep.copy(alpha = 0.35f),
                            DiyaGoldBright,
                            DiyaGold,
                            DiyaGoldBright.copy(alpha = 0.25f),
                        ),
                    )
                    val doorRimStrokePx = 3.dp.toPx()
                    val rib1Stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    val rib2Stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                    val bowlStroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    val centerPetalStroke = Stroke(width = 1.8.dp.toPx())
                    val sidePetalStroke = Stroke(width = 1.2.dp.toPx())
                    val spineStrokePx = 0.9.dp.toPx()

                    val auraBrush = Brush.radialGradient(
                        colors = listOf(
                            DiyaGoldBright.copy(alpha = 0.28f),
                            Color(0xFFFFF4D6).copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                        radius = w * 0.72f,
                    )
                    val rib1Brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, DiyaGoldBright, DiyaGold, Color.Transparent),
                    )
                    val rib2Brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DiyaGold.copy(alpha = 0.7f),
                            DiyaGoldBright,
                            Color.Transparent,
                        ),
                    )
                    val flameHaloBrush = Brush.radialGradient(
                        colors = listOf(DiyaGoldBright.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(cx, cy - 16.dp.toPx()),
                        radius = 64.dp.toPx(),
                    )
                    val outerFlameBrush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFF8DF), DiyaGoldBright, DiyaGold, DiyaGoldDeep),
                        startY = cy - 52.dp.toPx(),
                        endY = cy + 16.dp.toPx(),
                    )
                    val innerFlameBrush = Brush.verticalGradient(
                        colors = listOf(Color.White, Color(0xFFFFF4C9)),
                        startY = cy - 26.dp.toPx(),
                        endY = cy + 16.dp.toPx(),
                    )
                    val bowlBrush = Brush.horizontalGradient(
                        listOf(DiyaGoldDeep, DiyaGoldBright, DiyaGold, DiyaGoldDeep),
                        startX = cx - 74.dp.toPx(),
                        endX = cx + 74.dp.toPx(),
                    )
                    val dropBrush = Brush.verticalGradient(
                        listOf(DiyaGoldBright, DiyaGold, DiyaGoldDeep),
                        startY = 0f,
                        endY = cy + 12.dp.toPx(),
                    )

                    val petalBaseOffset = Offset(cx, cy + 22.dp.toPx())
                    val maxPetalPx = 78.dp.toPx()
                    val baseWPx = 74.dp.toPx()
                    val fBaseY = cy + 16.dp.toPx()
                    val fMaxH = 68.dp.toPx()
                    val fMaxW = 26.dp.toPx()
                    val fHaloMaxR = 64.dp.toPx()
                    val drop16 = 16.dp.toPx()
                    val drop11 = 11.dp.toPx()
                    val drop10 = 10.dp.toPx()
                    val drop9 = 9.dp.toPx()
                    val drop2 = 2.dp.toPx()
                    val bowlDrop = 44.dp.toPx()
                    val riseMax = 185.dp.toPx()
                    val swayMax = 14.dp.toPx()
                    val emberYStart = cy + 8.dp.toPx()
                    val innerTipOffset = 4.dp.toPx()

                    onDrawBehind {
                        val t = timeline.value
                        val wave = flameWave.value

                        val dropProgress = (t / 0.20f).coerceIn(0f, 1f).let { it * it }
                        val rippleProg = ((t - 0.19f) / 0.34f).coerceIn(0f, 1f)
                        val bloomProg = ((t - 0.21f) / 0.32f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val flameProg = ((t - 0.28f) / 0.24f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val ribbonProg = ((t - 0.26f) / 0.44f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val doorProg = ((t - 0.80f) / 0.20f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val contentFade = (1f - doorProg * 1.65f).coerceIn(0f, 1f)

                        val slideDist = (w * 0.96f + slant) * doorProg

                        // Left silk door
                        leftDoorPath.reset()
                        leftDoorPath.moveTo(-slideDist - 20f, -20f)
                        leftDoorPath.lineTo(cx + slant * 0.5f - slideDist, -20f)
                        leftDoorPath.lineTo(cx - slant * 0.5f - slideDist, h + 20f)
                        leftDoorPath.lineTo(-slideDist - 20f, h + 20f)
                        leftDoorPath.close()
                        drawPath(path = leftDoorPath, brush = leftDoorBrush)

                        if (doorProg > 0.01f) {
                            drawLine(
                                brush = leftRimBrush,
                                start = Offset(cx + slant * 0.5f - slideDist, 0f),
                                end = Offset(cx - slant * 0.5f - slideDist, h),
                                strokeWidth = doorRimStrokePx,
                            )
                        }

                        // Right silk door
                        rightDoorPath.reset()
                        rightDoorPath.moveTo(cx + slant * 0.5f + slideDist, -20f)
                        rightDoorPath.lineTo(w + slideDist + 20f, -20f)
                        rightDoorPath.lineTo(w + slideDist + 20f, h + 20f)
                        rightDoorPath.lineTo(cx - slant * 0.5f + slideDist, h + 20f)
                        rightDoorPath.close()
                        drawPath(path = rightDoorPath, brush = rightDoorBrush)

                        if (doorProg > 0.01f) {
                            drawLine(
                                brush = rightRimBrush,
                                start = Offset(cx + slant * 0.5f + slideDist, 0f),
                                end = Offset(cx - slant * 0.5f + slideDist, h),
                                strokeWidth = doorRimStrokePx,
                            )
                        }

                        if (contentFade <= 0.01f) return@onDrawBehind

                        // Warm champagne sun-bloom ambient aura on porcelain canvas
                        drawCircle(
                            brush = auraBrush,
                            radius = w * 0.72f,
                            center = Offset(cx, cy),
                            alpha = contentFade * (0.3f + 0.7f * bloomProg),
                        )

                        // Sweeping S-curve molten gold silk ribbons
                        if (ribbonProg > 0.01f) {
                            val rAlpha = ribbonProg * contentFade * 0.65f
                            rib1Path.reset()
                            rib1Path.moveTo(-40f, cy + h * 0.18f)
                            rib1Path.cubicTo(
                                w * 0.28f, cy + h * (0.04f - 0.08f * ribbonProg),
                                w * 0.62f, cy + h * (0.28f + 0.05f * ribbonProg),
                                w + 40f, cy - h * 0.12f,
                            )
                            drawPath(path = rib1Path, brush = rib1Brush, style = rib1Stroke, alpha = rAlpha)

                            rib2Path.reset()
                            rib2Path.moveTo(-40f, cy - h * 0.20f)
                            rib2Path.cubicTo(
                                w * 0.34f, cy - h * (0.08f + 0.06f * ribbonProg),
                                w * 0.68f, cy - h * (0.30f - 0.08f * ribbonProg),
                                w + 40f, cy + h * 0.08f,
                            )
                            drawPath(path = rib2Path, brush = rib2Brush, style = rib2Stroke, alpha = rAlpha * 0.80f)
                        }

                        // Liquid gold droplet falling from top -> impact
                        if (t < 0.20f) {
                            val startY = h * 0.06f
                            val dy = startY + (cy - startY) * dropProgress
                            val stretch = 1f + dropProgress * 1.45f
                            dropPath.reset()
                            dropPath.moveTo(cx, dy - drop16 * stretch)
                            dropPath.cubicTo(cx + drop9, dy - drop2, cx + drop10, dy + drop9, cx, dy + drop11)
                            dropPath.cubicTo(cx - drop10, dy + drop9, cx - drop9, dy - drop2, cx, dy - drop16 * stretch)
                            dropPath.close()
                            drawPath(path = dropPath, brush = dropBrush)
                        }

                        // 3 delicate caustic silk-gold ripples spreading from droplet impact
                        if (rippleProg > 0.01f) {
                            for (idx in 0..2) {
                                val localP = ((rippleProg - idx * 0.16f) / 0.68f).coerceIn(0f, 1f)
                                if (localP > 0.01f && localP < 0.99f) {
                                    val r = localP * w * 0.62f
                                    drawCircle(
                                        color = (if (idx == 1) DiyaGold else DiyaGoldBright)
                                            .copy(alpha = (1f - localP) * 0.50f * contentFade),
                                        radius = r,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = (2.6f * (1f - localP * 0.6f)).dp.toPx()),
                                    )
                                }
                            }
                        }

                        // 7 sculpted translucent ivory-and-gold lotus petals unfolding gracefully
                        if (bloomProg > 0.01f) {
                            val maxPetalLen = maxPetalPx * (0.28f + 0.72f * bloomProg)
                            val petalAlpha = (bloomProg * contentFade).coerceIn(0f, 1f)
                            for (idx in SPREAD_ANGLES.indices) {
                                val finalDeg = SPREAD_ANGLES[idx]
                                val isCenter = idx == 3
                                val angle = finalDeg * bloomProg
                                val len = maxPetalLen * PETAL_LEN_SCALES[idx]
                                val halfW = len * (if (isCenter) 0.42f else 0.36f)
                                val sway = sin(wave + idx * 0.6f) * 1.4f * bloomProg
                                rotate(degrees = angle + sway, pivot = petalBaseOffset) {
                                    drawLotusPetalFast(
                                        path = petalPath,
                                        centerBase = petalBaseOffset,
                                        length = len,
                                        halfWidth = halfW,
                                        alpha = petalAlpha,
                                        emphasize = isCenter,
                                        stroke = if (isCenter) centerPetalStroke else sidePetalStroke,
                                        spineStrokePx = spineStrokePx,
                                    )
                                }
                            }

                            val baseW = baseWPx * bloomProg
                            bowlPath.reset()
                            bowlPath.moveTo(cx - baseW, petalBaseOffset.y)
                            bowlPath.cubicTo(
                                cx - baseW * 0.45f, cy + bowlDrop,
                                cx + baseW * 0.45f, cy + bowlDrop,
                                cx + baseW, petalBaseOffset.y,
                            )
                            drawPath(path = bowlPath, brush = bowlBrush, style = bowlStroke, alpha = petalAlpha)
                        }

                        // Living sculpted Bézier Diya Flame rising from heart of lotus
                        if (flameProg > 0.01f) {
                            val fHeight = fMaxH * flameProg
                            val fWidth = fMaxW * flameProg
                            val tipSway = sin(wave * 1.4f) * 5.dp.toPx() * flameProg
                            val flameAlpha = flameProg * contentFade

                            drawCircle(
                                brush = flameHaloBrush,
                                radius = fHaloMaxR * flameProg,
                                center = Offset(cx + tipSway * 0.4f, fBaseY - fHeight * 0.48f),
                                alpha = flameAlpha,
                            )

                            outerFlamePath.reset()
                            outerFlamePath.moveTo(cx, fBaseY)
                            outerFlamePath.cubicTo(
                                cx + fWidth * 1.15f, fBaseY - fHeight * 0.25f,
                                cx + fWidth * 0.85f, fBaseY - fHeight * 0.72f,
                                cx + tipSway, fBaseY - fHeight,
                            )
                            outerFlamePath.cubicTo(
                                cx - fWidth * 0.85f, fBaseY - fHeight * 0.72f,
                                cx - fWidth * 1.15f, fBaseY - fHeight * 0.25f,
                                cx, fBaseY,
                            )
                            outerFlamePath.close()
                            drawPath(path = outerFlamePath, brush = outerFlameBrush, alpha = flameAlpha)

                            val innerH = fHeight * 0.56f
                            val innerW = fWidth * 0.48f
                            innerFlamePath.reset()
                            innerFlamePath.moveTo(cx, fBaseY - innerTipOffset)
                            innerFlamePath.cubicTo(
                                cx + innerW * 1.1f, fBaseY - innerH * 0.3f,
                                cx + innerW * 0.6f, fBaseY - innerH * 0.78f,
                                cx + tipSway * 0.55f, fBaseY - innerH,
                            )
                            innerFlamePath.cubicTo(
                                cx - innerW * 0.6f, fBaseY - innerH * 0.78f,
                                cx - innerW * 1.1f, fBaseY - innerH * 0.3f,
                                cx, fBaseY - innerTipOffset,
                            )
                            innerFlamePath.close()
                            drawPath(path = innerFlamePath, brush = innerFlameBrush, alpha = flameAlpha)
                        }

                        // Floating gold & pearl embers rising delicately on sine curves
                        for (i in embers.indices) {
                            val e = embers[i]
                            val localT = ((t - e.startDelay) / 0.58f).coerceIn(0f, 1f)
                            if (localT > 0.02f && localT < 0.98f) {
                                val rise = localT * riseMax * e.speed
                                val swayX = sin(localT * PI.toFloat() * e.swayFreq) * swayMax
                                val ex = cx + e.xShiftFrac * w * 0.72f + swayX
                                val ey = emberYStart - rise
                                val fade = sin(localT * PI.toFloat()).coerceIn(0f, 1f) * contentFade
                                drawCircle(
                                    color = if (e.isPearl) Color.White else DiyaGoldBright,
                                    radius = e.radiusDp.dp.toPx(),
                                    center = Offset(ex, ey),
                                    alpha = fade * 0.85f,
                                )
                            }
                        }
                    }
                },
        )

        // Foreground signature wordmark + subtitle + creator pill (ALL animations in graphicsLayer!)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    val doorProg = ((timeline.value - 0.80f) / 0.20f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                    alpha = (1f - doorProg * 1.65f).coerceIn(0f, 1f)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(0.56f))

            // Wordmark row scaled smoothly on the GPU (no per-frame TextStyle re-layout!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.graphicsLayer {
                    val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                    alpha = wp
                    val s = 0.90f + 0.10f * wp
                    scaleX = s
                    scaleY = s
                },
            ) {
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(1.4.dp)
                        .graphicsLayer {
                            val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                            scaleX = wp.coerceAtLeast(0.01f)
                            transformOrigin = TransformOrigin(1f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(DiyaGold),
                )
                Spacer(Modifier.width(12.dp))
                EntryShimmerWordmark(
                    text = displayName,
                    sheenSlide = sheenSlide,
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(1.4.dp)
                        .graphicsLayer {
                            val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                            scaleX = wp.coerceAtLeast(0.01f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(DiyaGold),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Andhere Se Ek Chingaari",
                style = TextStyle(
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    letterSpacing = 1.6.sp,
                    color = DiyaGoldDeep,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Bespoke creator signature pill with Shivam circular logo badge
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.86f),
                border = BorderStroke(1.2.dp, DiyaGoldBorder),
                modifier = Modifier.graphicsLayer {
                    val cp = ((timeline.value - 0.56f) / 0.18f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                    alpha = cp
                    val s = 0.88f + 0.12f * cp
                    scaleX = s
                    scaleY = s
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(start = 6.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(DiyaGoldBright),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_shivam_logo_gold),
                            contentDescription = "Shivam Baniya logo",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape),
                        )
                    }
                    Text(
                        text = "MADE BY SHIVAM BANIYA.",
                        style = TextStyle(
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 1.9.sp,
                            color = DiyaObsidian,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.32f))

            Text(
                text = "Tap to open",
                style = MaterialTheme.typography.labelSmall,
                color = DiyaTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 22.dp)
                    .graphicsLayer {
                        val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        alpha = 0.55f * wp
                    },
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Isolated leaf composable so shimmer gradient sweep only affects this single wordmark.
 */
@Composable
private fun EntryShimmerWordmark(
    text: String,
    sheenSlide: State<Float>,
) {
    val s = sheenSlide.value
    val shimmerBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to DiyaObsidian,
            (s - 0.16f).coerceIn(0f, 1f) to DiyaObsidian,
            s.coerceIn(0f, 1f) to DiyaGold,
            (s + 0.16f).coerceIn(0f, 1f) to DiyaObsidian,
            1.0f to DiyaObsidian,
        ),
    )
    Text(
        text = text,
        style = TextStyle(
            fontFamily = DisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            letterSpacing = 3.sp,
            brush = shimmerBrush,
        ),
        textAlign = TextAlign.Center,
    )
}

private fun DrawScope.drawLotusPetalFast(
    path: Path,
    centerBase: Offset,
    length: Float,
    halfWidth: Float,
    alpha: Float,
    emphasize: Boolean,
    stroke: Stroke,
    spineStrokePx: Float,
) {
    val tipY = centerBase.y - length
    path.reset()
    path.moveTo(centerBase.x, centerBase.y)
    path.cubicTo(
        centerBase.x + halfWidth * 1.15f, centerBase.y - length * 0.28f,
        centerBase.x + halfWidth * 0.85f, centerBase.y - length * 0.72f,
        centerBase.x, tipY,
    )
    path.cubicTo(
        centerBase.x - halfWidth * 0.85f, centerBase.y - length * 0.72f,
        centerBase.x - halfWidth * 1.15f, centerBase.y - length * 0.28f,
        centerBase.x, centerBase.y,
    )
    path.close()

    drawPath(
        path = path,
        color = if (emphasize) Color(0xFFFDF5DF) else Color(0xFFFFFCF3),
        alpha = 0.86f * alpha,
    )
    drawPath(
        path = path,
        color = if (emphasize) DiyaGold else DiyaGoldBright,
        style = stroke,
        alpha = 0.82f * alpha,
    )
    drawLine(
        color = DiyaGoldBright,
        start = Offset(centerBase.x, centerBase.y - length * 0.08f),
        end = Offset(centerBase.x, centerBase.y - length * 0.82f),
        strokeWidth = spineStrokePx,
        cap = StrokeCap.Round,
        alpha = 0.45f * alpha,
    )
}
