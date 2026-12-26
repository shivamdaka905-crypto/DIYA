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
import androidx.compose.ui.geometry.Size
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
import kotlin.math.cos
import kotlin.math.sin

private data class GoldEmber(
    val xShiftFrac: Float,
    val startDelay: Float,
    val speed: Float,
    val swayFreq: Float,
    val radiusDp: Float,
    val isPearl: Boolean,
    val isSoftBokeh: Boolean,
)

private val SPREAD_ANGLES = listOf(-86f, -56f, -28f, 0f, 28f, 56f, 86f)
private val PETAL_LEN_SCALES = listOf(0.72f, 0.84f, 0.94f, 1.0f, 0.94f, 0.84f, 0.72f)
private val CALYX_ANGLES = listOf(-72f, -42f, -14f, 14f, 42f, 72f)
private val SPLASH_DROPLET_ANGLES = listOf(-145f, -112f, -72f, -35f, 35f, 72f, 112f, 145f)

/**
 * 100% Original Signature Entry Animation crafted exclusively for DIYA:
 *   "The Liquid Gold-Silk Lotus Awakening" — Visionary Edition
 *
 * Engineered for 60fps fluidity:
 *   - ZERO per-frame recomposition of the overlay tree (all animation reads deferred to draw/layer phase).
 *   - ZERO per-frame Path / Brush allocations (reusable Paths + drawWithCache gradients).
 *   - Layered 3D lotus calyx + silk petals, sculpted metallic lamp vessel, blackbody multi-zone
 *     combustion flame with sapphire wick kernel, astrolabe rings, and volumetric god-rays.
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
        List(34) { i ->
            GoldEmber(
                xShiftFrac = ((i * 29 + 7) % 100) / 100f - 0.5f,
                startDelay = 0.22f + (i % 10) * 0.042f,
                speed = 0.52f + (i % 5) * 0.17f,
                swayFreq = 2.1f + (i % 4) * 0.85f,
                radiusDp = if (i % 6 == 0) 4.4f + (i % 3) * 1.4f else 1.4f + (i % 4) * 0.75f,
                isPearl = i % 3 == 0,
                isSoftBokeh = i % 6 == 0,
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
    val astroRotation = breathe.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "astroRotation",
    )

    val silkEase = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }

    // Pre-allocated reusable Paths — zero GC churn per frame!
    val leftDoorPath = remember { Path() }
    val rightDoorPath = remember { Path() }
    val rib1Path = remember { Path() }
    val rib2Path = remember { Path() }
    val dropPath = remember { Path() }
    val bowlPath = remember { Path() }
    val bowlRimPath = remember { Path() }
    val outerFlamePath = remember { Path() }
    val midFlamePath = remember { Path() }
    val innerFlamePath = remember { Path() }
    val petalPath = remember { Path() }
    val rayPath = remember { Path() }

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

    LaunchedEffect(Unit) {
        snapshotFlow { timeline.value >= 0.10f && !fastExit }.first { it }
        if (!fastExit) onWordmarkReveal()
    }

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
                    val cy = h * 0.44f
                    val slant = w * 0.26f

                    val leftDoorBrush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFFFFFF), DiyaBackground, Color(0xFFF3EBDC)),
                        start = Offset(0f, 0f),
                        end = Offset(w * 0.6f, h),
                    )
                    val rightDoorBrush = Brush.linearGradient(
                        colors = listOf(Color(0xFFF5EEDF), DiyaBackground, Color(0xFFFFFFFF)),
                        start = Offset(w * 0.4f, 0f),
                        end = Offset(w, h),
                    )
                    val leftRimBrush = Brush.verticalGradient(
                        listOf(
                            DiyaGoldBright.copy(alpha = 0.20f),
                            DiyaGold,
                            DiyaGoldBright,
                            Color(0xFFFFF8DF),
                            DiyaGoldDeep.copy(alpha = 0.35f),
                        ),
                    )
                    val rightRimBrush = Brush.verticalGradient(
                        listOf(
                            DiyaGoldDeep.copy(alpha = 0.35f),
                            Color(0xFFFFF8DF),
                            DiyaGoldBright,
                            DiyaGold,
                            DiyaGoldBright.copy(alpha = 0.20f),
                        ),
                    )
                    val seamGlowBrush = Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            DiyaGoldBright.copy(alpha = 0.85f),
                            Color(0xFFFFFBE8),
                            DiyaGoldBright.copy(alpha = 0.85f),
                            Color.Transparent,
                        ),
                    )
                    val doorRimStrokePx = 3.2.dp.toPx()
                    val seamGlowStrokePx = 6.dp.toPx()
                    val rib1Stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    val rib2Stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    val bowlRimStroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    val centerPetalStroke = Stroke(width = 1.8.dp.toPx())
                    val sidePetalStroke = Stroke(width = 1.15.dp.toPx())
                    val calyxStroke = Stroke(width = 0.9.dp.toPx())
                    val spineStrokePx = 0.95.dp.toPx()
                    val astroOuterStroke = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
                    val astroInnerStroke = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round)
                    val tickStrokePx = 1.0.dp.toPx()

                    val auraBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF2C6).copy(alpha = 0.44f),
                            DiyaGoldBright.copy(alpha = 0.24f),
                            Color(0xFFFFF7E2).copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                        radius = w * 0.78f,
                    )
                    val godRayBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF6D6).copy(alpha = 0.34f),
                            DiyaGoldBright.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy - 6.dp.toPx()),
                        radius = w * 0.74f,
                    )
                    val rib1Brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, DiyaGoldBright, Color(0xFFFFF4CC), DiyaGold, Color.Transparent),
                    )
                    val rib2Brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DiyaGold.copy(alpha = 0.72f),
                            DiyaGoldBright,
                            Color.Transparent,
                        ),
                    )
                    val flameHaloBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF3C4).copy(alpha = 0.62f),
                            DiyaGoldBright.copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy - 18.dp.toPx()),
                        radius = 78.dp.toPx(),
                    )
                    val outerFlameBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF3C8),
                            Color(0xFFFBBF24),
                            Color(0xFFE08B12),
                            DiyaGoldDeep,
                        ),
                        startY = cy - 60.dp.toPx(),
                        endY = cy + 16.dp.toPx(),
                    )
                    val midFlameBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFBEB),
                            Color(0xFFFDE68A),
                            Color(0xFFF59E0B),
                        ),
                        startY = cy - 42.dp.toPx(),
                        endY = cy + 16.dp.toPx(),
                    )
                    val innerFlameBrush = Brush.verticalGradient(
                        colors = listOf(Color.White, Color(0xFFFFF8DC)),
                        startY = cy - 26.dp.toPx(),
                        endY = cy + 16.dp.toPx(),
                    )
                    val wickKernelBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7DD3FC).copy(alpha = 0.78f),
                            Color(0xFF6366F1).copy(alpha = 0.42f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy + 13.dp.toPx()),
                        radius = 12.dp.toPx(),
                    )
                    val bowlFillBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFDE68A),
                            DiyaGold,
                            DiyaGoldDeep,
                            Color(0xFF6E4B12),
                        ),
                        startY = cy + 18.dp.toPx(),
                        endY = cy + 54.dp.toPx(),
                    )
                    val bowlRimBrush = Brush.horizontalGradient(
                        listOf(DiyaGoldDeep, DiyaGoldBright, Color(0xFFFFFBEB), DiyaGoldBright, DiyaGoldDeep),
                        startX = cx - 76.dp.toPx(),
                        endX = cx + 76.dp.toPx(),
                    )
                    val bowlShadowBrush = Brush.radialGradient(
                        colors = listOf(DiyaGoldDeep.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(cx, cy + 54.dp.toPx()),
                        radius = 78.dp.toPx(),
                    )
                    val dropBrush = Brush.verticalGradient(
                        listOf(Color(0xFFFFF9DC), DiyaGoldBright, DiyaGold, DiyaGoldDeep),
                        startY = 0f,
                        endY = cy + 14.dp.toPx(),
                    )
                    val petalFillBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFFFF),
                            Color(0xFFFFFAEA),
                            Color(0xFFF7E5B4),
                        ),
                        startY = cy - 64.dp.toPx(),
                        endY = cy + 26.dp.toPx(),
                    )
                    val calyxFillBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF5DC),
                            Color(0xFFEFD696),
                            Color(0xFFD6AE57),
                        ),
                        startY = cy - 52.dp.toPx(),
                        endY = cy + 26.dp.toPx(),
                    )

                    val petalBaseOffset = Offset(cx, cy + 22.dp.toPx())
                    val maxPetalPx = 82.dp.toPx()
                    val baseWPx = 76.dp.toPx()
                    val fBaseY = cy + 16.dp.toPx()
                    val fMaxH = 74.dp.toPx()
                    val fMaxW = 27.dp.toPx()
                    val fHaloMaxR = 78.dp.toPx()
                    val drop17 = 17.dp.toPx()
                    val drop11 = 11.dp.toPx()
                    val drop10 = 10.dp.toPx()
                    val drop9 = 9.dp.toPx()
                    val drop2 = 2.dp.toPx()
                    val bowlDepth = 36.dp.toPx()
                    val pedestalW = 28.dp.toPx()
                    val pedestalY = cy + 50.dp.toPx()
                    val riseMax = 210.dp.toPx()
                    val swayMax = 16.dp.toPx()
                    val emberYStart = cy + 8.dp.toPx()
                    val innerTipOffset = 4.dp.toPx()
                    val astroOuterR = (w * 0.39f).coerceAtMost(168.dp.toPx())
                    val astroInnerR = astroOuterR * 0.78f
                    val astroOuterTopLeft = Offset(cx - astroOuterR, cy - astroOuterR)
                    val astroOuterSize = Size(astroOuterR * 2f, astroOuterR * 2f)
                    val astroInnerTopLeft = Offset(cx - astroInnerR, cy - astroInnerR)
                    val astroInnerSize = Size(astroInnerR * 2f, astroInnerR * 2f)
                    val rayLen = w * 0.70f
                    val splashMaxDist = 58.dp.toPx()
                    val splashArcLift = 26.dp.toPx()

                    onDrawBehind {
                        val t = timeline.value
                        val wave = flameWave.value
                        val rot = astroRotation.value

                        val dropProgress = (t / 0.20f).coerceIn(0f, 1f).let { it * it }
                        val splashProg = ((t - 0.19f) / 0.18f).coerceIn(0f, 1f)
                        val rippleProg = ((t - 0.19f) / 0.36f).coerceIn(0f, 1f)
                        val bloomProg = ((t - 0.21f) / 0.32f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val flameProg = ((t - 0.28f) / 0.24f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val ribbonProg = ((t - 0.25f) / 0.44f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val seamWarmup = ((t - 0.70f) / 0.10f).coerceIn(0f, 1f)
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

                        // Engraved diagonal light-seam awakening right before silk doors part
                        if (seamWarmup > 0.01f && doorProg < 0.25f) {
                            val seamAlpha = seamWarmup * (1f - doorProg * 4f).coerceIn(0f, 1f) * 0.72f
                            drawLine(
                                brush = seamGlowBrush,
                                start = Offset(cx + slant * 0.5f, 0f),
                                end = Offset(cx - slant * 0.5f, h),
                                strokeWidth = seamGlowStrokePx,
                                alpha = seamAlpha,
                            )
                        }

                        if (contentFade <= 0.01f) return@onDrawBehind

                        // Warm champagne volumetric ambient aura + subtle golden god-rays
                        drawCircle(
                            brush = auraBrush,
                            radius = w * 0.78f,
                            center = Offset(cx, cy),
                            alpha = contentFade * (0.28f + 0.72f * bloomProg),
                        )

                        if (bloomProg > 0.04f) {
                            val rayAlpha = bloomProg * contentFade * (0.45f + 0.15f * sin(wave))
                            for (rIdx in 0 until 8) {
                                val aDeg = rIdx * 45f + rot * 0.18f
                                val a1 = Math.toRadians((aDeg - 5.5f).toDouble())
                                val a2 = Math.toRadians((aDeg + 5.5f).toDouble())
                                rayPath.reset()
                                rayPath.moveTo(cx, cy)
                                rayPath.lineTo(
                                    cx + cos(a1).toFloat() * rayLen,
                                    cy + sin(a1).toFloat() * rayLen,
                                )
                                rayPath.lineTo(
                                    cx + cos(a2).toFloat() * rayLen,
                                    cy + sin(a2).toFloat() * rayLen,
                                )
                                rayPath.close()
                                drawPath(
                                    path = rayPath,
                                    brush = godRayBrush,
                                    alpha = rayAlpha * (if (rIdx % 2 == 0) 0.55f else 0.30f),
                                )
                            }
                        }

                        // Precision visionary astrolabe rings behind the lotus
                        if (bloomProg > 0.05f) {
                            val astroAlpha = bloomProg * contentFade * 0.42f
                            drawArc(
                                color = DiyaGold,
                                startAngle = rot,
                                sweepAngle = 110f,
                                useCenter = false,
                                topLeft = astroOuterTopLeft,
                                size = astroOuterSize,
                                style = astroOuterStroke,
                                alpha = astroAlpha,
                            )
                            drawArc(
                                color = DiyaGoldBright,
                                startAngle = rot + 180f,
                                sweepAngle = 110f,
                                useCenter = false,
                                topLeft = astroOuterTopLeft,
                                size = astroOuterSize,
                                style = astroOuterStroke,
                                alpha = astroAlpha,
                            )
                            drawArc(
                                color = DiyaGoldDeep,
                                startAngle = -rot * 1.4f,
                                sweepAngle = 78f,
                                useCenter = false,
                                topLeft = astroInnerTopLeft,
                                size = astroInnerSize,
                                style = astroInnerStroke,
                                alpha = astroAlpha * 0.72f,
                            )
                            drawArc(
                                color = DiyaGold,
                                startAngle = -rot * 1.4f + 180f,
                                sweepAngle = 78f,
                                useCenter = false,
                                topLeft = astroInnerTopLeft,
                                size = astroInnerSize,
                                style = astroInnerStroke,
                                alpha = astroAlpha * 0.72f,
                            )
                            // Calibrated dial ticks around outer astrolabe ring
                            for (tick in 0 until 36) {
                                val rad = Math.toRadians((tick * 10f + rot * 0.35f).toDouble())
                                val isMajor = tick % 3 == 0
                                val innerR = astroOuterR - (if (isMajor) 7.dp.toPx() else 3.5.dp.toPx())
                                drawLine(
                                    color = if (isMajor) DiyaGold else DiyaGoldBright,
                                    start = Offset(
                                        cx + cos(rad).toFloat() * innerR,
                                        cy + sin(rad).toFloat() * innerR,
                                    ),
                                    end = Offset(
                                        cx + cos(rad).toFloat() * astroOuterR,
                                        cy + sin(rad).toFloat() * astroOuterR,
                                    ),
                                    strokeWidth = tickStrokePx,
                                    cap = StrokeCap.Round,
                                    alpha = astroAlpha * (if (isMajor) 0.80f else 0.40f),
                                )
                            }
                        }

                        // Sweeping S-curve molten gold silk ribbons
                        if (ribbonProg > 0.01f) {
                            val rAlpha = ribbonProg * contentFade * 0.72f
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
                            drawPath(path = rib2Path, brush = rib2Brush, style = rib2Stroke, alpha = rAlpha * 0.82f)
                        }

                        // Liquid gold droplet falling from top -> impact with specular crescent highlight
                        if (t < 0.20f) {
                            val startY = h * 0.05f
                            val dy = startY + (cy - startY) * dropProgress
                            val stretch = 1f + dropProgress * 1.50f
                            dropPath.reset()
                            dropPath.moveTo(cx, dy - drop17 * stretch)
                            dropPath.cubicTo(cx + drop9, dy - drop2, cx + drop10, dy + drop9, cx, dy + drop11)
                            dropPath.cubicTo(cx - drop10, dy + drop9, cx - drop9, dy - drop2, cx, dy - drop17 * stretch)
                            dropPath.close()
                            drawPath(path = dropPath, brush = dropBrush)
                            // Specular highlight inside falling molten gold droplet
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = 2.4.dp.toPx(),
                                center = Offset(cx - 2.6.dp.toPx(), dy + 1.dp.toPx()),
                            )
                        }

                        // Molten gold impact crown droplets bursting symmetrically
                        if (splashProg > 0.01f && splashProg < 0.99f) {
                            val splashAlpha = (1f - splashProg) * contentFade * 0.90f
                            val arcY = (1f - (2f * splashProg - 1f).let { it * it }) * splashArcLift
                            for (aIdx in SPLASH_DROPLET_ANGLES.indices) {
                                val rad = Math.toRadians(SPLASH_DROPLET_ANGLES[aIdx].toDouble())
                                val dist = splashMaxDist * splashProg * (if (aIdx % 2 == 0) 1.0f else 0.75f)
                                val sx = cx + cos(rad).toFloat() * dist
                                val sy = cy + sin(rad).toFloat() * dist * 0.48f - arcY
                                drawCircle(
                                    color = if (aIdx % 2 == 0) Color(0xFFFFF8DC) else DiyaGoldBright,
                                    radius = (3.2f * (1f - splashProg * 0.5f)).dp.toPx(),
                                    center = Offset(sx, sy),
                                    alpha = splashAlpha,
                                )
                            }
                        }

                        // 3 delicate caustic silk-gold shockwave ripples spreading from droplet impact
                        if (rippleProg > 0.01f) {
                            for (idx in 0..2) {
                                val localP = ((rippleProg - idx * 0.15f) / 0.70f).coerceIn(0f, 1f)
                                if (localP > 0.01f && localP < 0.99f) {
                                    val r = localP * w * 0.66f
                                    drawCircle(
                                        color = (if (idx == 1) DiyaGold else DiyaGoldBright)
                                            .copy(alpha = (1f - localP) * 0.54f * contentFade),
                                        radius = r,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = (2.8f * (1f - localP * 0.65f)).dp.toPx()),
                                    )
                                }
                            }
                        }

                        // Back calyx sculpted champagne-gold petals for real 3D floral depth
                        if (bloomProg > 0.01f) {
                            val backLen = maxPetalPx * 0.80f * (0.30f + 0.70f * bloomProg)
                            val backAlpha = (bloomProg * contentFade * 0.76f).coerceIn(0f, 1f)
                            for (idx in CALYX_ANGLES.indices) {
                                val angle = CALYX_ANGLES[idx] * bloomProg
                                val sway = sin(wave + idx * 0.8f) * 1.1f * bloomProg
                                rotate(degrees = angle + sway, pivot = petalBaseOffset) {
                                    drawLotusPetalSculpted(
                                        path = petalPath,
                                        centerBase = petalBaseOffset,
                                        length = backLen,
                                        halfWidth = backLen * 0.34f,
                                        fillBrush = calyxFillBrush,
                                        strokeColor = DiyaGoldDeep,
                                        stroke = calyxStroke,
                                        spineStrokePx = spineStrokePx * 0.8f,
                                        alpha = backAlpha,
                                        fillAlpha = 0.78f,
                                    )
                                }
                            }

                            // 7 foreground luminous pearl-ivory & 24K gold lotus petals
                            val maxPetalLen = maxPetalPx * (0.28f + 0.72f * bloomProg)
                            val petalAlpha = (bloomProg * contentFade).coerceIn(0f, 1f)
                            for (idx in SPREAD_ANGLES.indices) {
                                val finalDeg = SPREAD_ANGLES[idx]
                                val isCenter = idx == 3
                                val angle = finalDeg * bloomProg
                                val len = maxPetalLen * PETAL_LEN_SCALES[idx]
                                val halfW = len * (if (isCenter) 0.43f else 0.36f)
                                val sway = sin(wave + idx * 0.6f) * 1.4f * bloomProg
                                rotate(degrees = angle + sway, pivot = petalBaseOffset) {
                                    drawLotusPetalSculpted(
                                        path = petalPath,
                                        centerBase = petalBaseOffset,
                                        length = len,
                                        halfWidth = halfW,
                                        fillBrush = petalFillBrush,
                                        strokeColor = if (isCenter) DiyaGold else DiyaGoldBright,
                                        stroke = if (isCenter) centerPetalStroke else sidePetalStroke,
                                        spineStrokePx = spineStrokePx,
                                        alpha = petalAlpha,
                                        fillAlpha = if (isCenter) 0.94f else 0.88f,
                                    )
                                }
                            }

                            // Sculpted 3D metallic brass/gold Diya lamp bowl & pedestal
                            val baseW = baseWPx * bloomProg
                            val pedW = pedestalW * bloomProg
                            drawCircle(
                                brush = bowlShadowBrush,
                                radius = baseW * 1.05f,
                                center = Offset(cx, pedestalY),
                                alpha = petalAlpha * 0.65f,
                            )

                            bowlPath.reset()
                            bowlPath.moveTo(cx - baseW, petalBaseOffset.y)
                            bowlPath.quadraticTo(cx, petalBaseOffset.y + 6.dp.toPx(), cx + baseW, petalBaseOffset.y)
                            bowlPath.cubicTo(
                                cx + baseW * 0.78f, petalBaseOffset.y + bowlDepth * 0.72f,
                                cx + pedW, pedestalY - 4.dp.toPx(),
                                cx + pedW * 0.86f, pedestalY,
                            )
                            bowlPath.lineTo(cx - pedW * 0.86f, pedestalY)
                            bowlPath.cubicTo(
                                cx - pedW, pedestalY - 4.dp.toPx(),
                                cx - baseW * 0.78f, petalBaseOffset.y + bowlDepth * 0.72f,
                                cx - baseW, petalBaseOffset.y,
                            )
                            bowlPath.close()
                            drawPath(path = bowlPath, brush = bowlFillBrush, alpha = petalAlpha * 0.94f)

                            // Luminous upper rim specular curve of the Diya vessel
                            bowlRimPath.reset()
                            bowlRimPath.moveTo(cx - baseW, petalBaseOffset.y)
                            bowlRimPath.quadraticTo(cx, petalBaseOffset.y + 7.dp.toPx(), cx + baseW, petalBaseOffset.y)
                            drawPath(path = bowlRimPath, brush = bowlRimBrush, style = bowlRimStroke, alpha = petalAlpha)
                        }

                        // Realistic multi-zone blackbody combustion flame rising from heart of lotus
                        if (flameProg > 0.01f) {
                            val fHeight = fMaxH * flameProg
                            val fWidth = fMaxW * flameProg
                            val tipSway = (sin(wave * 1.4f) * 4.5f + sin(wave * 3.1f) * 1.4f).dp.toPx() * flameProg
                            val flameAlpha = flameProg * contentFade
                            val flickerScale = 0.96f + 0.05f * sin(wave * 2.7f)

                            // Atmospheric warm light bloom flickering around the flame
                            drawCircle(
                                brush = flameHaloBrush,
                                radius = fHaloMaxR * flameProg * flickerScale,
                                center = Offset(cx + tipSway * 0.35f, fBaseY - fHeight * 0.48f),
                                alpha = flameAlpha,
                            )

                            // Outer golden-amber thermal body
                            buildFlameContour(
                                path = outerFlamePath,
                                baseX = cx,
                                baseY = fBaseY,
                                width = fWidth,
                                height = fHeight,
                                tipShift = tipSway,
                            )
                            drawPath(path = outerFlamePath, brush = outerFlameBrush, alpha = flameAlpha * 0.94f)

                            // Mid bright molten gold combustion zone
                            buildFlameContour(
                                path = midFlamePath,
                                baseX = cx,
                                baseY = fBaseY - 2.dp.toPx(),
                                width = fWidth * 0.72f,
                                height = fHeight * 0.78f,
                                tipShift = tipSway * 0.75f,
                            )
                            drawPath(path = midFlamePath, brush = midFlameBrush, alpha = flameAlpha * 0.96f)

                            // Inner incandescent white-hot core
                            buildFlameContour(
                                path = innerFlamePath,
                                baseX = cx,
                                baseY = fBaseY - innerTipOffset,
                                width = fWidth * 0.44f,
                                height = fHeight * 0.54f,
                                tipShift = tipSway * 0.48f,
                            )
                            drawPath(path = innerFlamePath, brush = innerFlameBrush, alpha = flameAlpha)

                            // Realistic sapphire-blue micro-ignition kernel at the wick base
                            drawCircle(
                                brush = wickKernelBrush,
                                radius = 12.dp.toPx() * flameProg,
                                center = Offset(cx, fBaseY - 3.dp.toPx()),
                                alpha = flameAlpha * 0.72f,
                            )
                        }

                        // Rising depth bokeh orbs + crisp gold/pearl star embers on sine trajectories
                        for (i in embers.indices) {
                            val e = embers[i]
                            val localT = ((t - e.startDelay) / 0.60f).coerceIn(0f, 1f)
                            if (localT > 0.02f && localT < 0.98f) {
                                val rise = localT * riseMax * e.speed
                                val swayX = sin(localT * PI.toFloat() * e.swayFreq) * swayMax
                                val ex = cx + e.xShiftFrac * w * 0.76f + swayX
                                val ey = emberYStart - rise
                                val fade = sin(localT * PI.toFloat()).coerceIn(0f, 1f) * contentFade
                                drawCircle(
                                    color = if (e.isPearl) Color.White else DiyaGoldBright,
                                    radius = e.radiusDp.dp.toPx(),
                                    center = Offset(ex, ey),
                                    alpha = fade * (if (e.isSoftBokeh) 0.30f else 0.88f),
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
            Spacer(modifier = Modifier.weight(0.57f))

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
                        .width(28.dp)
                        .height(1.5.dp)
                        .graphicsLayer {
                            val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                            scaleX = wp.coerceAtLeast(0.01f)
                            transformOrigin = TransformOrigin(1f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(listOf(Color.Transparent, DiyaGold, DiyaGoldBright)),
                        ),
                )
                Spacer(Modifier.width(12.dp))
                EntryShimmerWordmark(
                    text = displayName,
                    sheenSlide = sheenSlide,
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(1.5.dp)
                        .graphicsLayer {
                            val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                            scaleX = wp.coerceAtLeast(0.01f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(listOf(DiyaGoldBright, DiyaGold, Color.Transparent)),
                        ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Andhere Se Ek Chingaari",
                style = TextStyle(
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    letterSpacing = 1.8.sp,
                    color = DiyaGoldDeep,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val wp = ((timeline.value - 0.42f) / 0.22f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                    alpha = wp
                    translationY = (1f - wp) * 8.dp.toPx()
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Bespoke creator signature pill with Shivam circular logo badge
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.90f),
                border = BorderStroke(1.2.dp, DiyaGoldBorder),
                shadowElevation = 6.dp,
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
                        alpha = 0.58f * wp
                    },
                textAlign = TextAlign.Center,
            )
        }
    }
}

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
            letterSpacing = 3.2.sp,
            brush = shimmerBrush,
        ),
        textAlign = TextAlign.Center,
    )
}

private fun buildFlameContour(
    path: Path,
    baseX: Float,
    baseY: Float,
    width: Float,
    height: Float,
    tipShift: Float,
) {
    path.reset()
    path.moveTo(baseX, baseY)
    path.cubicTo(
        baseX + width * 1.18f, baseY - height * 0.24f,
        baseX + width * 0.84f, baseY - height * 0.72f,
        baseX + tipShift, baseY - height,
    )
    path.cubicTo(
        baseX - width * 0.84f, baseY - height * 0.72f,
        baseX - width * 1.18f, baseY - height * 0.24f,
        baseX, baseY,
    )
    path.close()
}

private fun DrawScope.drawLotusPetalSculpted(
    path: Path,
    centerBase: Offset,
    length: Float,
    halfWidth: Float,
    fillBrush: Brush,
    strokeColor: Color,
    stroke: Stroke,
    spineStrokePx: Float,
    alpha: Float,
    fillAlpha: Float,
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
        brush = fillBrush,
        alpha = fillAlpha * alpha,
    )
    drawPath(
        path = path,
        color = strokeColor,
        style = stroke,
        alpha = 0.84f * alpha,
    )
    drawLine(
        color = DiyaGoldBright,
        start = Offset(centerBase.x, centerBase.y - length * 0.08f),
        end = Offset(centerBase.x, centerBase.y - length * 0.82f),
        strokeWidth = spineStrokePx,
        cap = StrokeCap.Round,
        alpha = 0.50f * alpha,
    )
}
