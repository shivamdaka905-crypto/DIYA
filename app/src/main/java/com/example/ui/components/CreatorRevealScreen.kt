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
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.InterFont
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.sin

private data class CinemaEmber(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val phaseOffset: Float,
    val speed: Float,
)

private val CinemaVoid = Color(0xFF060504)
private val CinemaObsidian = Color(0xFF0F0C08)
private val CinemaUmber = Color(0xFF19130B)
private val CinemaIvory = Color(0xFFFBF7EE)
private val CinemaChampagne = Color(0xFFE7D3A7)
private val CinemaMutedGold = Color(0xFFCBB17E)

/**
 * Ultra-cinematic, luxury-editorial creator reveal screen shown right after
 * the lotus doors open. Zero overlapping badges, obsidian studio lighting,
 * Ken Burns slow zoom, brushed 24K gold hairline framing, and whisper-quiet embers.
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

    val embers = remember {
        List(12) { i ->
            CinemaEmber(
                xFrac = ((i * 29 + 13) % 88 + 6) / 100f,
                yFrac = ((i * 47 + 19) % 82 + 10) / 100f,
                radiusDp = 1.2f + (i % 3) * 0.7f,
                phaseOffset = i * 0.62f,
                speed = 0.42f + (i % 4) * 0.14f,
            )
        }
    }

    val staticZero = remember { mutableFloatStateOf(0f) }
    val staticSheen = remember { mutableFloatStateOf(-0.8f) }

    val pulseWave: State<Float>
    val sheenSlide: State<Float>

    if (active) {
        val ambient = rememberInfiniteTransition(label = "creatorCinemaAmbient")
        pulseWave = ambient.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulseWave",
        )
        sheenSlide = ambient.animateFloat(
            initialValue = -0.8f,
            targetValue = 1.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sheenSlide",
        )
    } else {
        pulseWave = staticZero
        sheenSlide = staticSheen
    }

    val cinemaEase = remember { CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f) }

    LaunchedEffect(active) {
        if (active) onAppear()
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
                animationSpec = tween(durationMillis = 3400, easing = LinearEasing),
            )
            onFinished()
        }
    }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { timeline.value >= 0.80f }.first { it }
        onExiting()
    }

    val frameShape = remember { RoundedCornerShape(30.dp) }
    val innerFrameShape = remember { RoundedCornerShape(24.dp) }
    val goldFrameBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFF1C6).copy(alpha = 0.85f),
                DiyaGoldBright.copy(alpha = 0.90f),
                DiyaGoldDeep.copy(alpha = 0.55f),
                DiyaGold.copy(alpha = 0.80f),
                Color(0xFFFFF4D1).copy(alpha = 0.72f),
            ),
        )
    }
    val innerGlassRim = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.30f),
                Color.Transparent,
                DiyaGoldBright.copy(alpha = 0.16f),
            ),
        )
    }
    val lowerFadeScrim = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.50f to Color.Transparent,
                0.70f to CinemaVoid.copy(alpha = 0.55f),
                0.86f to CinemaVoid.copy(alpha = 0.90f),
                1.0f to CinemaVoid.copy(alpha = 0.98f),
            ),
        )
    }
    val topEdgeVignette = remember {
        Brush.verticalGradient(
            colors = listOf(
                CinemaVoid.copy(alpha = 0.42f),
                Color.Transparent,
            ),
        )
    }
    val cinemaSweepBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFFFFF4D6).copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.10f),
                Color.Transparent,
            ),
            start = Offset.Zero,
            end = Offset(180f, 180f),
        )
    }
    val progressBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(DiyaGoldDeep, DiyaGold, DiyaGoldBright, Color(0xFFFFF3C6)),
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
                val w = size.width
                val h = size.height
                val bgBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to CinemaVoid,
                        0.36f to CinemaObsidian,
                        0.68f to CinemaUmber.copy(alpha = 0.78f),
                        1.0f to CinemaVoid,
                    ),
                )
                val spotlightCenter = Offset(w * 0.5f, h * 0.36f)
                val spotlightRadius = w * 0.82f
                val spotlightBrush = Brush.radialGradient(
                    colors = listOf(
                        DiyaGoldBright.copy(alpha = 0.22f),
                        DiyaGold.copy(alpha = 0.09f),
                        Color.Transparent,
                    ),
                    center = spotlightCenter,
                    radius = spotlightRadius,
                )
                val topBeamBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF1C1).copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, 0f),
                    radius = w * 0.72f,
                )
                val flareBrush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        DiyaGold.copy(alpha = 0.16f),
                        DiyaGoldBright.copy(alpha = 0.55f),
                        DiyaGold.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    startX = w * 0.04f,
                    endX = w * 0.96f,
                )
                val ringStrokeOuter = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round)
                val ringStrokeInner = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round)
                val ringR1 = (w * 0.45f).coerceAtMost(200.dp.toPx())
                val ringR2 = ringR1 + 22.dp.toPx()

                onDrawBehind {
                    val t = timeline.value
                    val enter = (t / 0.30f).coerceIn(0f, 1f).let { cinemaEase.transform(it) }
                    val wave = pulseWave.value

                    drawRect(bgBrush)
                    drawCircle(topBeamBrush, radius = w * 0.72f, center = Offset(w * 0.5f, 0f), alpha = enter)
                    drawCircle(
                        brush = spotlightBrush,
                        radius = spotlightRadius,
                        center = spotlightCenter,
                        alpha = enter * (0.86f + 0.14f * sin(wave)),
                    )

                    // Subtle anamorphic lens flare right behind the portrait crown
                    drawLine(
                        brush = flareBrush,
                        start = Offset(w * 0.04f, h * 0.255f),
                        end = Offset(w * 0.96f, h * 0.255f),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        alpha = enter * (0.42f + 0.20f * sin(wave + 0.7f)),
                    )

                    // Two whisper-thin breathing concentric studio halo rings
                    drawCircle(
                        color = DiyaGoldBright,
                        radius = ringR1 + sin(wave) * 3.dp.toPx(),
                        center = spotlightCenter,
                        style = ringStrokeInner,
                        alpha = 0.14f * enter,
                    )
                    drawCircle(
                        color = DiyaGold,
                        radius = ringR2 - sin(wave) * 2.dp.toPx(),
                        center = spotlightCenter,
                        style = ringStrokeOuter,
                        alpha = 0.08f * enter,
                    )

                    // 12 sparse floating champagne embers
                    for (i in embers.indices) {
                        val e = embers[i]
                        val driftY = ((t * 0.32f * e.speed + e.phaseOffset) % 1f) * 38.dp.toPx()
                        val swayX = sin(wave + e.phaseOffset) * 8.dp.toPx()
                        val px = w * e.xFrac + swayX
                        val py = h * e.yFrac - driftY
                        val emberAlpha = (0.20f + 0.45f * sin(wave + e.phaseOffset * 1.3f)).coerceIn(0.08f, 0.72f) * enter
                        drawCircle(
                            color = if (i % 2 == 0) DiyaGoldBright else CinemaChampagne,
                            radius = e.radiusDp.dp.toPx(),
                            center = Offset(px, py),
                            alpha = emberAlpha,
                        )
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!exiting && timeline.value < 0.88f) exiting = true
            }
            .testTag("creator_reveal_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(0.32f))

            // Minimal cinema header tag
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.graphicsLayer {
                    val enter = ((timeline.value - 0.04f) / 0.24f).coerceIn(0f, 1f).let { cinemaEase.transform(it) }
                    alpha = enter
                    translationY = (1f - enter) * 14.dp.toPx()
                },
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(0.8.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, DiyaGoldBright.copy(alpha = 0.75f)))),
                )
                Text(
                    text = "PRESENTED BY",
                    style = TextStyle(
                        fontFamily = InterFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 3.8.sp,
                        color = CinemaChampagne.copy(alpha = 0.88f),
                    ),
                )
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(0.8.dp)
                        .background(Brush.horizontalGradient(listOf(DiyaGoldBright.copy(alpha = 0.75f), Color.Transparent))),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Hero Editorial Portrait Frame (clean rounded cinema card, zero edge clipping)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val enter = (timeline.value / 0.30f).coerceIn(0f, 1f).let { cinemaEase.transform(it) }
                        val floatY = sin(pulseWave.value) * 3.dp.toPx()
                        translationY = (1f - enter) * 38.dp.toPx() + floatY
                        val s = 0.90f + 0.10f * enter
                        scaleX = s
                        scaleY = s
                        alpha = enter
                    },
            ) {
                Surface(
                    shape = frameShape,
                    color = CinemaObsidian,
                    border = BorderStroke(width = 1.4.dp, brush = goldFrameBrush),
                    modifier = Modifier
                        .size(width = 272.dp, height = 348.dp)
                        .shadow(
                            elevation = 30.dp,
                            shape = frameShape,
                            ambientColor = Color.Black,
                            spotColor = DiyaGold.copy(alpha = 0.34f),
                        ),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Subtle Ken Burns slow cinematic zoom on creator portrait
                        Image(
                            painter = painterResource(id = R.drawable.img_shivam_cutout),
                            contentDescription = "Shivam Baniya — Creator of Diya",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val zoom = 1.0f + 0.065f * timeline.value
                                    scaleX = zoom
                                    scaleY = zoom
                                },
                        )

                        // Soft top edge shadow for depth
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .align(Alignment.TopCenter)
                                .background(topEdgeVignette),
                        )

                        // Deep bottom vignette cleanly dissolving lower shirt text into obsidian
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(lowerFadeScrim),
                        )

                        // Delicate glass-prism diagonal sweep
                        Box(
                            modifier = Modifier
                                .size(width = 180.dp, height = 560.dp)
                                .graphicsLayer {
                                    rotationZ = 24f
                                    translationX = (sheenSlide.value - 0.1f) * 360.dp.toPx()
                                    translationY = -80.dp.toPx()
                                }
                                .background(cinemaSweepBrush),
                        )

                        // Inner hairline bezel highlight
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .border(0.8.dp, innerGlassRim, innerFrameShape),
                        )

                        // Clean centered pill badge inside the dark bottom fade (zero overlap!)
                        Surface(
                            shape = CircleShape,
                            color = CinemaVoid.copy(alpha = 0.62f),
                            border = BorderStroke(0.8.dp, DiyaGoldBright.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = DiyaGoldBright,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "CREATOR OF DIYA",
                                    style = TextStyle(
                                        fontFamily = DisplayFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 2.4.sp,
                                        color = CinemaIvory,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Clean standalone SB monogram divider BELOW the photo (never overlapping!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.graphicsLayer {
                    val enter = ((timeline.value - 0.14f) / 0.24f).coerceIn(0f, 1f).let { cinemaEase.transform(it) }
                    alpha = enter
                    translationY = (1f - enter) * 14.dp.toPx()
                },
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(0.8.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, DiyaGold.copy(alpha = 0.65f)))),
                )
                Surface(
                    shape = CircleShape,
                    color = CinemaObsidian,
                    border = BorderStroke(1.2.dp, DiyaGoldBright.copy(alpha = 0.85f)),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "SB",
                            style = TextStyle(
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.2.sp,
                                color = DiyaGoldBright,
                            ),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(0.8.dp)
                        .background(Brush.horizontalGradient(listOf(DiyaGold.copy(alpha = 0.65f), Color.Transparent))),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clean bold cinema title with refined ivory-to-champagne sweep
            Box(
                modifier = Modifier.graphicsLayer {
                    val enter = ((timeline.value - 0.18f) / 0.24f).coerceIn(0f, 1f).let { cinemaEase.transform(it) }
                    alpha = enter
                    val s = 0.94f + 0.06f * enter
                    scaleX = s
                    scaleY = s
                },
            ) {
                CreatorCinemaTitle(sheenSlide = sheenSlide)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "VISION  ·  VOICE  ·  INNOVATION",
                style = TextStyle(
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    letterSpacing = 3.0.sp,
                    color = CinemaMutedGold.copy(alpha = 0.85f),
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val enter = ((timeline.value - 0.24f) / 0.24f).coerceIn(0f, 1f).let { cinemaEase.transform(it) }
                    alpha = enter
                },
            )

            Spacer(modifier = Modifier.weight(0.58f))

            // Razor-thin gold progress hairline
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = (timeline.value / 0.88f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(progressBrush),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Sleek obsidian-gold glass CTA pill (48.dp touch target)
            Surface(
                shape = CircleShape,
                color = CinemaObsidian.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, goldFrameBrush),
                modifier = Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .clickable { if (!exiting) exiting = true }
                    .testTag("creator_reveal_continue"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 28.dp),
                ) {
                    Text(
                        text = "Aage Badho",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = CinemaIvory,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Continue to Diya",
                        tint = DiyaGoldBright,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun CreatorCinemaTitle(sheenSlide: State<Float>) {
    val s = sheenSlide.value
    val shimmerBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to CinemaIvory,
            (s - 0.18f).coerceIn(0f, 1f) to CinemaIvory,
            s.coerceIn(0f, 1f) to DiyaGoldBright,
            (s + 0.18f).coerceIn(0f, 1f) to CinemaIvory,
            1.0f to CinemaIvory,
        ),
    )
    Text(
        text = "SHIVAM BANIYA",
        style = TextStyle(
            fontFamily = DisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
            letterSpacing = 3.2.sp,
            brush = shimmerBrush,
        ),
        textAlign = TextAlign.Center,
    )
}
