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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaShadowWarm
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.InterFont
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class RevealParticle(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val phaseOffset: Float,
    val driftSpeed: Float,
    val isPearl: Boolean,
    val isSoftBokeh: Boolean,
)

/**
 * Dedicated full-screen animated creator reveal shown immediately after
 * the "Diya • Made by Shivam Baniya." silk lotus doors open.
 *
 * Visionary Edition:
 *   - Counter-rotating calibrated golden astrolabe rings & dual glowing orbital satellites.
 *   - Anamorphic horizontal light flare + volumetric champagne halo behind the arch.
 *   - Double-beveled glass-prism portrait arch with dual diagonal prism sweep.
 *   - Infinite animations only run while `active == true`; zero per-frame allocs.
 */
@Composable
fun CreatorRevealScreen(
    active: Boolean = true,
    onAppear: () -> Unit = {},
    onExiting: () -> Unit = {},
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeline = remember { Animatable(0f) }
    var exiting by remember { mutableStateOf(false) }

    val particles = remember {
        List(32) { i ->
            RevealParticle(
                xFrac = ((i * 37 + 11) % 100) / 100f,
                yFrac = ((i * 53 + 17) % 100) / 100f,
                radiusDp = if (i % 6 == 0) 4.6f + (i % 3) * 1.4f else 1.6f + (i % 4) * 0.85f,
                phaseOffset = i * 0.48f,
                driftSpeed = 0.58f + (i % 5) * 0.14f,
                isPearl = i % 3 == 0,
                isSoftBokeh = i % 6 == 0,
            )
        }
    }

    val staticZero = remember { mutableFloatStateOf(0f) }
    val staticSheen = remember { mutableFloatStateOf(-0.6f) }

    val orbitDeg: State<Float>
    val floatWave: State<Float>
    val sheenSlide: State<Float>

    if (active) {
        val ambient = rememberInfiniteTransition(label = "creatorAmbient")
        orbitDeg = ambient.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitDeg",
        )
        floatWave = ambient.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "floatWave",
        )
        sheenSlide = ambient.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sheenSlide",
        )
    } else {
        orbitDeg = staticZero
        floatWave = staticZero
        sheenSlide = staticSheen
    }

    val silkEase = remember { CubicBezierEasing(0.18f, 1.0f, 0.32f, 1.0f) }

    LaunchedEffect(active) {
        if (active) {
            onAppear()
        }
    }

    LaunchedEffect(active, exiting) {
        if (!active) {
            timeline.snapTo(0.08f)
            return@LaunchedEffect
        }
        if (exiting) {
            onExiting()
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            )
            onFinished()
        } else {
            timeline.snapTo(0f)
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 3200, easing = LinearEasing),
            )
            onFinished()
        }
    }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { timeline.value >= 0.78f }.first { it }
        onExiting()
    }

    val portraitArchShape = remember {
        RoundedCornerShape(
            topStart = 138.dp,
            topEnd = 138.dp,
            bottomStart = 34.dp,
            bottomEnd = 34.dp,
        )
    }
    val innerArchShape = remember {
        RoundedCornerShape(
            topStart = 132.dp,
            topEnd = 132.dp,
            bottomStart = 28.dp,
            bottomEnd = 28.dp,
        )
    }
    val archBorderBrush = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFFFFF8DC), DiyaGoldBright, DiyaGold, DiyaGoldDeep, DiyaGoldBright),
        )
    }
    val innerRimBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.80f),
                DiyaGoldBright.copy(alpha = 0.35f),
                Color.Transparent,
            ),
        )
    }
    val vignetteBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                DiyaObsidian.copy(alpha = 0.56f),
                DiyaObsidian.copy(alpha = 0.88f),
            ),
        )
    }
    val progressBarBrush = remember {
        Brush.horizontalGradient(
            listOf(DiyaGoldDeep, DiyaGold, DiyaGoldBright),
        )
    }
    val sheenBandBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.30f),
                Color(0xFFFFF6D6).copy(alpha = 0.16f),
                Color.Transparent,
            ),
            start = Offset.Zero,
            end = Offset(160f, 160f),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val exitFade = 1f - ((timeline.value - 0.88f) / 0.12f).coerceIn(0f, 1f)
                alpha = exitFade
            }
            .drawWithCache {
                val bgBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), DiyaBackground, Color(0xFFF4ECDA)),
                )
                onDrawBehind { drawRect(bgBrush) }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!exiting && timeline.value < 0.88f) exiting = true
            }
            .testTag("creator_reveal_screen"),
    ) {
        // Cached ambient aura, calibrated astrolabe arcs, anamorphic flare, and depth particles
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val cx = w * 0.5f
                    val cy = h * 0.39f
                    val ringRadius = (w * 0.42f).coerceAtMost(192.dp.toPx())
                    val ringOuterOffset = 13.dp.toPx()
                    val ringInnerOffset = 14.dp.toPx()
                    val ringSize = Size(ringRadius * 2f, ringRadius * 2f)
                    val outerRingSize = Size((ringRadius + ringOuterOffset) * 2f, (ringRadius + ringOuterOffset) * 2f)
                    val innerRingSize = Size((ringRadius - ringInnerOffset) * 2f, (ringRadius - ringInnerOffset) * 2f)
                    val mainTopLeft = Offset(cx - ringRadius, cy - ringRadius)
                    val outerTopLeft = Offset(cx - ringRadius - ringOuterOffset, cy - ringRadius - ringOuterOffset)
                    val innerTopLeft = Offset(cx - ringRadius + ringInnerOffset, cy - ringRadius + ringInnerOffset)
                    val innerStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    val outerStroke = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round)
                    val hairlineStroke = Stroke(width = 0.75.dp.toPx(), cap = StrokeCap.Round)
                    val tickStrokePx = 0.9.dp.toPx()
                    val dotRadius = 4.2.dp.toPx()
                    val satHaloRadius = 11.dp.toPx()
                    val swayAmp = 11.dp.toPx()
                    val driftAmp = 32.dp.toPx()
                    val auraRadius = w * 0.68f
                    val auraBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF3C8).copy(alpha = 0.40f),
                            DiyaGoldBright.copy(alpha = 0.24f),
                            Color(0xFFFFF6DE).copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                        radius = auraRadius,
                    )
                    val flareBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DiyaGoldBright.copy(alpha = 0.34f),
                            Color(0xFFFFFBEB).copy(alpha = 0.65f),
                            DiyaGoldBright.copy(alpha = 0.34f),
                            Color.Transparent,
                        ),
                        startX = cx - w * 0.48f,
                        endX = cx + w * 0.48f,
                    )

                    onDrawBehind {
                        val t = timeline.value
                        val cardEnter = (t / 0.28f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                        val orbit = orbitDeg.value
                        val wave = floatWave.value

                        drawCircle(
                            brush = auraBrush,
                            radius = auraRadius,
                            center = Offset(cx, cy),
                            alpha = cardEnter,
                        )

                        // Subtle horizontal anamorphic light flare passing behind the portrait crown
                        val flareAlpha = cardEnter * (0.45f + 0.25f * sin(wave))
                        drawLine(
                            brush = flareBrush,
                            start = Offset(cx - w * 0.48f, cy - 34.dp.toPx()),
                            end = Offset(cx + w * 0.48f, cy - 34.dp.toPx()),
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            alpha = flareAlpha,
                        )

                        // Concentric counter-rotating astrolabe orbital tracks
                        drawArc(
                            color = DiyaGold,
                            startAngle = orbit,
                            sweepAngle = 115f,
                            useCenter = false,
                            topLeft = mainTopLeft,
                            size = ringSize,
                            style = innerStroke,
                            alpha = 0.42f * cardEnter,
                        )
                        drawArc(
                            color = DiyaGoldBright,
                            startAngle = orbit + 185f,
                            sweepAngle = 92f,
                            useCenter = false,
                            topLeft = outerTopLeft,
                            size = outerRingSize,
                            style = outerStroke,
                            alpha = 0.48f * cardEnter,
                        )
                        drawArc(
                            color = DiyaGoldDeep,
                            startAngle = -orbit * 1.35f,
                            sweepAngle = 76f,
                            useCenter = false,
                            topLeft = innerTopLeft,
                            size = innerRingSize,
                            style = hairlineStroke,
                            alpha = 0.34f * cardEnter,
                        )

                        // 24 calibrated radial dial ticks on the main orbital halo
                        for (tick in 0 until 24) {
                            val rad = Math.toRadians((tick * 15f + orbit * 0.4f).toDouble())
                            val isMajor = tick % 3 == 0
                            val tickInner = ringRadius + ringOuterOffset - (if (isMajor) 6.dp.toPx() else 3.dp.toPx())
                            val tickOuter = ringRadius + ringOuterOffset
                            drawLine(
                                color = if (isMajor) DiyaGold else DiyaGoldBright,
                                start = Offset(cx + cos(rad).toFloat() * tickInner, cy + sin(rad).toFloat() * tickInner),
                                end = Offset(cx + cos(rad).toFloat() * tickOuter, cy + sin(rad).toFloat() * tickOuter),
                                strokeWidth = tickStrokePx,
                                cap = StrokeCap.Round,
                                alpha = (if (isMajor) 0.50f else 0.25f) * cardEnter,
                            )
                        }

                        // Primary orbital satellite with soft glow
                        val dotAngleRad = Math.toRadians((orbit + 115f).toDouble())
                        val dx = cx + cos(dotAngleRad).toFloat() * ringRadius
                        val dy = cy + sin(dotAngleRad).toFloat() * ringRadius
                        drawCircle(
                            color = DiyaGoldBright.copy(alpha = 0.24f),
                            radius = satHaloRadius,
                            center = Offset(dx, dy),
                            alpha = cardEnter,
                        )
                        drawCircle(
                            color = Color.White,
                            radius = dotRadius * 0.65f,
                            center = Offset(dx, dy),
                            alpha = 0.95f * cardEnter,
                        )

                        // Secondary counter-orbiting satellite
                        val sat2AngleRad = Math.toRadians((-orbit * 1.35f + 76f).toDouble())
                        val dx2 = cx + cos(sat2AngleRad).toFloat() * (ringRadius - ringInnerOffset)
                        val dy2 = cy + sin(sat2AngleRad).toFloat() * (ringRadius - ringInnerOffset)
                        drawCircle(
                            color = DiyaGoldBright,
                            radius = 2.8.dp.toPx(),
                            center = Offset(dx2, dy2),
                            alpha = 0.78f * cardEnter,
                        )

                        for (i in particles.indices) {
                            val p = particles[i]
                            val yOffset = (t * 0.25f * p.driftSpeed + p.phaseOffset) % 1f
                            val px = w * p.xFrac + sin(wave + p.phaseOffset) * swayAmp
                            val py = h * (p.yFrac * 0.85f + 0.08f) - yOffset * driftAmp
                            val pAlpha = (0.35f + 0.45f * sin(wave + p.phaseOffset * 1.4f)).coerceIn(0.15f, 0.88f) * cardEnter
                            drawCircle(
                                color = if (p.isPearl) Color.White else DiyaGoldBright,
                                radius = p.radiusDp.dp.toPx(),
                                center = Offset(px, py),
                                alpha = pAlpha * (if (p.isSoftBokeh) 0.34f else 0.95f),
                            )
                        }
                    }
                },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(0.42f))

            // Double-beveled sculpted arched portrait card promoted cleanly to its own GPU RenderNode
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier.graphicsLayer {
                    val cardEnter = (timeline.value / 0.28f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                    val floatY = sin(floatWave.value) * 4.dp.toPx()
                    translationY = (1f - cardEnter) * 46.dp.toPx() + floatY
                    val s = 0.88f + 0.12f * cardEnter
                    scaleX = s
                    scaleY = s
                    alpha = cardEnter
                },
            ) {
                Surface(
                    shape = portraitArchShape,
                    color = Color(0xFFFDFBF7),
                    border = BorderStroke(width = 2.2.dp, brush = archBorderBrush),
                    modifier = Modifier
                        .size(width = 266.dp, height = 344.dp)
                        .shadow(
                            elevation = 22.dp,
                            shape = portraitArchShape,
                            ambientColor = DiyaShadowWarm,
                            spotColor = DiyaGold.copy(alpha = 0.46f),
                        ),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_shivam_cutout),
                            contentDescription = "Shivam Baniya — Creator of Diya",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Delicate inner pearl rim bezel inside the 24K gold arch frame
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .border(1.dp, innerRimBrush, innerArchShape),
                        )

                        // GPU-translated diagonal glass-prism sheen (zero Brush rebuild per frame!)
                        Box(
                            modifier = Modifier
                                .size(width = 190.dp, height = 540.dp)
                                .graphicsLayer {
                                    rotationZ = 22f
                                    translationX = (sheenSlide.value - 0.15f) * 330.dp.toPx()
                                    translationY = -70.dp.toPx()
                                }
                                .background(sheenBandBrush),
                        )

                        // Editorial obsidian-gold bottom vignette overlay
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp)
                                .align(Alignment.BottomCenter)
                                .background(vignetteBrush),
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = DiyaGoldBright,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "CREATOR OF DIYA",
                                style = TextStyle(
                                    fontFamily = DisplayFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp,
                                    letterSpacing = 2.1.sp,
                                    color = Color(0xFFFFF8E8),
                                ),
                            )
                        }
                    }
                }

                // Elevated 24K gold "SB" monogram seal overlapping the bottom edge of the arch
                Surface(
                    shape = CircleShape,
                    color = DiyaObsidian,
                    border = BorderStroke(2.dp, DiyaGoldBright),
                    modifier = Modifier
                        .offset(y = 20.dp)
                        .size(46.dp)
                        .shadow(12.dp, CircleShape, ambientColor = DiyaShadowWarm),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .border(0.8.dp, DiyaGold.copy(alpha = 0.5f), CircleShape),
                        )
                        Text(
                            text = "SB",
                            style = TextStyle(
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 1.sp,
                                color = DiyaGoldBright,
                            ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(40.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = ((timeline.value - 0.16f) / 0.24f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                },
            ) {
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(1.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, DiyaGold))),
                )
                Text(
                    text = "MADE BY",
                    style = TextStyle(
                        fontFamily = InterFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        letterSpacing = 3.4.sp,
                        color = DiyaGoldDeep,
                    ),
                )
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(1.dp)
                        .background(Brush.horizontalGradient(listOf(DiyaGold, Color.Transparent))),
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Box(
                modifier = Modifier.graphicsLayer {
                    val textEnter = ((timeline.value - 0.16f) / 0.24f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                    alpha = textEnter
                    val s = 0.93f + 0.07f * textEnter
                    scaleX = s
                    scaleY = s
                },
            ) {
                CreatorShimmerTitle(sheenSlide = sheenSlide)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Vision  •  Voice  •  Innovation",
                style = TextStyle(
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    letterSpacing = 1.4.sp,
                    color = DiyaTextSecondary,
                ),
                modifier = Modifier.graphicsLayer {
                    alpha = ((timeline.value - 0.16f) / 0.24f).coerceIn(0f, 1f).let { silkEase.transform(it) }
                },
            )

            Spacer(modifier = Modifier.weight(0.65f))

            // GPU-scaled gold progress hairline
            Box(
                modifier = Modifier
                    .width(156.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(DiyaGoldTint),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = (timeline.value / 0.88f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(progressBarBrush),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = CircleShape,
                color = DiyaGoldTint.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, DiyaGoldBorder),
                modifier = Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .clickable { if (!exiting) exiting = true }
                    .testTag("creator_reveal_continue"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = "Aage Badho",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = DiyaObsidian,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Continue to Diya",
                        tint = DiyaGoldDeep,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))
        }
    }
}

@Composable
private fun CreatorShimmerTitle(sheenSlide: State<Float>) {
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
        text = "SHIVAM BANIYA",
        style = TextStyle(
            fontFamily = DisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
            letterSpacing = 2.4.sp,
            brush = shimmerBrush,
        ),
        textAlign = TextAlign.Center,
    )
}
