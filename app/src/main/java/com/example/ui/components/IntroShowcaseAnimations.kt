package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSuccessTint
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class StarSeed(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speed: Float,
    val phase: Float,
    val isAccent: Boolean,
)

@Composable
fun CosmicParticleField(
    isSpeaking: Boolean,
    beatIndex: Int,
    modifier: Modifier = Modifier,
) {
    val stars = remember {
        List(44) { i ->
            StarSeed(
                xFrac = ((i * 37 + 13) % 100) / 100f,
                yFrac = ((i * 61 + 29) % 100) / 100f,
                radiusDp = if (i % 7 == 0) 3.4f + (i % 3) * 1.1f else 1.0f + (i % 3) * 0.7f,
                speed = 0.45f + (i % 5) * 0.24f,
                phase = i * 0.55f,
                isAccent = i % 3 == 0,
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "cosmic")
    val drift = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "drift",
    )

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val mistCenter = Offset(w * 0.5f, h * 0.34f)
                val mistRadius = w * 0.64f
                val goldMistBrush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF4D2), DiyaGold.copy(alpha = 0.5f), Color.Transparent),
                    center = mistCenter,
                    radius = mistRadius,
                )
                val slateMistBrush = Brush.radialGradient(
                    colors = listOf(DiyaGold.copy(alpha = 0.35f), DiyaTextSecondary.copy(alpha = 0.28f), Color.Transparent),
                    center = mistCenter,
                    radius = mistRadius,
                )
                val haloStroke1 = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.9.dp.toPx())
                val haloStroke2 = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7.dp.toPx())
                val dxAmp = 11.dp.toPx()
                val twoPi = (2f * PI).toFloat()

                onDrawBehind {
                    val d = drift.value
                    val mistAlpha = if (isSpeaking) 0.16f else 0.08f
                    drawCircle(
                        brush = if (beatIndex % 2 == 0) goldMistBrush else slateMistBrush,
                        radius = mistRadius,
                        center = mistCenter,
                        alpha = mistAlpha,
                    )

                    // Subtle visionary horizon halo rings breathing with Diya's voice
                    val breath = 1f + sin(d * 2f) * 0.03f
                    drawCircle(
                        color = DiyaGold,
                        radius = w * 0.42f * breath,
                        center = mistCenter,
                        style = haloStroke1,
                        alpha = if (isSpeaking) 0.14f else 0.07f,
                    )
                    drawCircle(
                        color = DiyaGoldBorder,
                        radius = w * 0.62f * (2f - breath),
                        center = mistCenter,
                        style = haloStroke2,
                        alpha = if (isSpeaking) 0.10f else 0.05f,
                    )

                    val speakingScale = if (isSpeaking) 0.68f else 0.38f
                    for (i in stars.indices) {
                        val s = stars[i]
                        val dx = sin(d * s.speed + s.phase) * dxAmp
                        val dy = ((s.yFrac - (d / twoPi) * 0.08f * s.speed) % 1f).let {
                            if (it < 0f) it + 1f else it
                        } * h
                        val twinkle = 0.18f + 0.50f * abs(sin(d * 1.2f + s.phase))
                        val isBokeh = s.radiusDp > 3f
                        drawCircle(
                            color = if (s.isAccent) DiyaGold else DiyaTextSecondary,
                            radius = s.radiusDp.dp.toPx(),
                            center = Offset((s.xFrac * w + dx).coerceIn(0f, w), dy),
                            alpha = twinkle * speakingScale * (if (isBokeh) 0.36f else 1f),
                        )
                    }
                }
            },
    )
}

@Composable
fun FloatingMemoryShowcase(
    isEnglish: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "memFloat")
    val bob = transition.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bob",
    )
    val items = remember(isEnglish) {
        if (isEnglish) {
            listOf(
                "Mom's Birthday • 14 Nov",
                "Fav Song • Kesariya",
                "Rahul • Call Anytime",
            )
        } else {
            listOf(
                "Maa ka Birthday • 14 Nov",
                "Fav Gaana • Kesariya",
                "Rahul • WhatsApp Fast",
            )
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { idx, label ->
            Surface(
                shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                color = DiyaSurface,
                border = BorderStroke(1.dp, if (idx == 0) DiyaGoldBorder else DiyaBorder),
                modifier = Modifier
                    .weight(1f)
                    // GPU translation instead of padding() eliminates per-frame layout passes!
                    .graphicsLayer {
                        val offsetY = if (idx % 2 == 0) bob.value else -bob.value
                        translationY = offsetY.dp.toPx()
                    },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = if (idx == 0) DiyaGold else DiyaTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun AnimatedActionShowcaseCard(
    showcaseIndex: Int,
    isEnglish: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "showcase")
    val waveClock = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave",
    )
    val spinDeg = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )
    val pulseScale = transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    AnimatedContent(
        targetState = showcaseIndex.coerceIn(0, 3),
        transitionSpec = {
            (fadeIn(tween(DiyaTokens.MotionDurationMs)) + slideInVertically { it / 6 } + scaleIn(initialScale = 0.98f)) togetherWith
                (fadeOut(tween(150)) + slideOutVertically { -it / 6 })
        },
        label = "actionShowcase",
        modifier = modifier.fillMaxWidth(),
    ) { cardIdx ->
        when (cardIdx) {
            // 0: Animated WhatsApp Voice Note Card
            0 -> {
                Surface(
                    shape = RoundedCornerShape(DiyaTokens.CardRadius),
                    color = DiyaSurface,
                    border = BorderStroke(1.dp, DiyaBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(DiyaTokens.CardPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(DiyaTokens.IconContainerSize)
                                        .graphicsLayer {
                                            val s = pulseScale.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .clip(RoundedCornerShape(DiyaTokens.IconContainerRadius))
                                        .background(DiyaGoldTint),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = null,
                                        tint = DiyaGold,
                                        modifier = Modifier.size(DiyaTokens.IconSize),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "WhatsApp Voice Note • Rahul",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DiyaTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isEnglish) "\"Bro, reaching in 10 mins!\"" else "\"Bhai, 10 minute me pahunch rahi hoon!\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DiyaTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    tint = DiyaSuccess,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (isEnglish) "Sent" else "Bhej diya",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaSuccess,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiyaSurfaceRaised)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = DiyaGold,
                                modifier = Modifier.size(18.dp),
                            )
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (b in 0 until 20) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(18.dp)
                                            .graphicsLayer {
                                                scaleY = 0.25f + 0.70f * abs(sin(waveClock.value + b * 0.45f))
                                            }
                                            .clip(CircleShape)
                                            .background(if (b < 14) DiyaGold else DiyaTextTertiary.copy(alpha = 0.45f)),
                                    )
                                }
                            }
                            Text(
                                text = "0:06",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        }
                    }
                }
            }

            // 1: Animated Live Calling Card
            1 -> {
                Surface(
                    shape = RoundedCornerShape(DiyaTokens.CardRadius),
                    color = DiyaSurface,
                    border = BorderStroke(1.dp, DiyaBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(DiyaTokens.CardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    val s = pulseScale.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiyaGoldTint)
                                .border(1.dp, DiyaGoldBorder, RoundedCornerShape(12.dp)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                tint = DiyaGold,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEnglish) "Hands-Free Call • Mom" else "Awaaz se Call • Maa",
                                style = MaterialTheme.typography.titleMedium,
                                color = DiyaTextPrimary,
                            )
                            Text(
                                text = if (isEnglish) "WhatsApp & Phone calls via voice" else "WhatsApp ya Phone call — sirf naam bolo",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (i in 0 until 5) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .graphicsLayer {
                                            scaleY = (7f + 15f * abs(sin(waveClock.value + i * 0.7f))) / 22f
                                        }
                                        .clip(CircleShape)
                                        .background(DiyaGold),
                                )
                            }
                        }
                    }
                }
            }

            // 2: Animated Music & YouTube Card
            2 -> {
                Surface(
                    shape = RoundedCornerShape(DiyaTokens.CardRadius),
                    color = DiyaSurface,
                    border = BorderStroke(1.dp, DiyaBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(DiyaTokens.CardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer { rotationZ = spinDeg.value }
                                .clip(CircleShape)
                                .background(DiyaSurfaceRaised)
                                .border(1.dp, DiyaGoldBorder, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = DiyaGold,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kesariya • YouTube & Gaane",
                                style = MaterialTheme.typography.titleMedium,
                                color = DiyaTextPrimary,
                            )
                            Text(
                                text = if (isEnglish) "Plays songs & opens YouTube videos" else "Favourite gaane aur YouTube turant chalaye",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            for (i in 0 until 5) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(0.5f, 1f)
                                            scaleY = (7f + 15f * abs(sin(waveClock.value * 1.15f + i * 0.6f))) / 22f
                                        }
                                        .clip(CircleShape)
                                        .background(if (i % 2 == 0) DiyaGold else DiyaTextSecondary),
                                )
                            }
                        }
                    }
                }
            }

            // 3: Animated Alarms, Reminders & Phone Control Card
            else -> {
                Surface(
                    shape = RoundedCornerShape(DiyaTokens.CardRadius),
                    color = DiyaSurface,
                    border = BorderStroke(1.dp, DiyaBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(DiyaTokens.CardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    val s = pulseScale.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiyaGoldTint)
                                .border(1.dp, DiyaGoldBorder, RoundedCornerShape(12.dp)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = DiyaGold,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEnglish) "Alarms, Reminders & Torch" else "Alarm, Reminder aur Phone Control",
                                style = MaterialTheme.typography.titleMedium,
                                color = DiyaTextPrimary,
                            )
                            Text(
                                text = if (isEnglish) "\"Remind in 10m\" • Flashlight • Apps" else "\"10 min me yaad dilana\" • Torch • Apps",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        }
                        DiyaIconBadge(icon = Icons.Rounded.FlashlightOn, active = true)
                    }
                }
            }
        }
    }
}

@Composable
fun WhatsAppAutoSendMiniPreview(
    accessibilityReady: Boolean,
    isEnglish: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "waDemo")
    val stepPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waStep",
    )
    val activeStep = stepPhase.toInt().coerceIn(0, 2)

    Surface(
        shape = RoundedCornerShape(DiyaTokens.CardRadius),
        color = DiyaSurface,
        border = BorderStroke(1.dp, if (accessibilityReady) DiyaSuccess.copy(alpha = 0.35f) else DiyaBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (accessibilityReady) DiyaSuccess else DiyaGold,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isEnglish) {
                        if (accessibilityReady) "WhatsApp Auto-Send Active!" else "How Auto-Send works once enabled:"
                    } else {
                        if (accessibilityReady) "WhatsApp Auto-Send Chalu Hai!" else "ON hote hi Diya aise khud bhejegi:"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = if (accessibilityReady) DiyaSuccess else DiyaTextPrimary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val steps = if (isEnglish) {
                    listOf(
                        Icons.Rounded.RecordVoiceOver to "1. Speak",
                        Icons.Rounded.GraphicEq to "2. Voice Clip",
                        Icons.AutoMirrored.Rounded.Send to "3. Auto-Send",
                    )
                } else {
                    listOf(
                        Icons.Rounded.RecordVoiceOver to "1. Bolo",
                        Icons.Rounded.GraphicEq to "2. Voice Note",
                        Icons.AutoMirrored.Rounded.Send to "3. Khud Bheje",
                    )
                }

                steps.forEachIndexed { idx, (icon, label) ->
                    val lit = accessibilityReady || idx == activeStep
                    val accent = if (accessibilityReady) DiyaSuccess else DiyaGold
                    val tintBg = if (accessibilityReady) DiyaSuccessTint else DiyaGoldTint
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.ChipRadius),
                        color = if (lit) tintBg else DiyaSurfaceRaised,
                        border = BorderStroke(1.dp, if (lit) accent.copy(alpha = 0.45f) else DiyaBorder),
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (lit) 1f else 0.55f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = if (lit) accent else DiyaTextTertiary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lit) DiyaTextPrimary else DiyaTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BawaalCapabilityMarquee(
    isEnglish: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "bawaalMarquee")
    val pulseGlow = transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseGlow",
    )
    val floatTimer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3.99f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "floatTimer",
    )
    val activeIdx = floatTimer.toInt().coerceIn(0, 3)

    val phrases = if (isEnglish) {
        listOf(
            "✨ Whatever you ask, I can do for you!",
            "📞 Placing calls, alarms, messages & replies!",
            "🔔 Reading & replying to notifications instantly!",
            "🔥 Anything you need — Diya handles it all!",
        )
    } else {
        listOf(
            "✨ जो कहोगे, वह सब मैं कर सकती हूँ!",
            "📞 कॉल लगाना, अलार्म, मैसेजेस और रिप्लाई!",
            "🔔 नोटिफ़िकेशन्स पढ़ना और झटपट जवाब देना!",
            "🔥 कुछ भी हो, सब कुछ मैं संभाल सकती हूँ!",
        )
    }

    Surface(
        shape = RoundedCornerShape(DiyaTokens.CardRadius),
        color = DiyaSurface,
        border = BorderStroke(1.5.dp, DiyaGoldBorder),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = pulseGlow.value
                scaleX = 0.99f + (s - 1f) * 0.02f
                scaleY = 0.99f + (s - 1f) * 0.02f
            },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = DiyaGold,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isEnglish) "DIYA SUPER POWERS" else "दिया की खास ताकतें",
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = DiyaGold,
                )
            }

            AnimatedContent(
                targetState = phrases[activeIdx],
                transitionSpec = {
                    (fadeIn(tween(350)) + slideInVertically { it / 2 }) togetherWith
                        (fadeOut(tween(200)) + slideOutVertically { -it / 2 })
                },
                label = "bawaalPhrase",
            ) { phrase ->
                Text(
                    text = phrase,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = DiyaTextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun UniverseOrbitRing(
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "universeOrbit")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitAngle",
    )

    val icons = listOf(
        Icons.Rounded.Call,
        Icons.Rounded.Alarm,
        Icons.Rounded.Chat,
        Icons.Rounded.Notifications,
        Icons.Rounded.MusicNote,
        Icons.Rounded.AutoAwesome,
    )

    Box(
        modifier = modifier.size(236.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Precision concentric golden orbital tracks & counter-rotating pulse arcs
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val trackR = 104.dp.toPx()
                    val outerArcR = 114.dp.toPx()
                    val trackStroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    val arcStroke = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.3.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                    val outerTopLeft = Offset(cx - outerArcR, cy - outerArcR)
                    val outerSize = androidx.compose.ui.geometry.Size(outerArcR * 2f, outerArcR * 2f)

                    onDrawBehind {
                        drawCircle(
                            color = DiyaGoldBorder,
                            radius = trackR,
                            center = Offset(cx, cy),
                            style = trackStroke,
                            alpha = 0.42f,
                        )
                        drawArc(
                            color = DiyaGold,
                            startAngle = -orbitAngle * 1.3f,
                            sweepAngle = 72f,
                            useCenter = false,
                            topLeft = outerTopLeft,
                            size = outerSize,
                            style = arcStroke,
                            alpha = 0.48f,
                        )
                        drawArc(
                            color = DiyaGold,
                            startAngle = -orbitAngle * 1.3f + 180f,
                            sweepAngle = 72f,
                            useCenter = false,
                            topLeft = outerTopLeft,
                            size = outerSize,
                            style = arcStroke,
                            alpha = 0.48f,
                        )
                    }
                },
        )

        val radiusDp = 104.dp
        icons.forEachIndexed { idx, icon ->
            val angleDeg = orbitAngle + (idx * (360f / icons.size))
            val angleRad = (angleDeg * PI / 180.0).toFloat()
            val x = (cos(angleRad.toDouble()) * radiusDp.value).dp
            val y = (sin(angleRad.toDouble()) * radiusDp.value).dp

            Surface(
                shape = CircleShape,
                color = DiyaSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.1.dp, DiyaGoldBorder),
                shadowElevation = 5.dp,
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        translationX = x.toPx()
                        translationY = y.toPx()
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = DiyaGold,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}


