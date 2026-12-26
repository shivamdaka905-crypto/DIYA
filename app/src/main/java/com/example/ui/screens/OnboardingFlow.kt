package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.automation.DiyaAccessibilityService
import com.example.automation.DiyaNotificationListener
import com.example.data.AiProviderPreset
import com.example.data.CustomServerFormat
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import com.example.ui.DiyaViewModel
import com.example.ui.components.AnimatedActionShowcaseCard
import com.example.ui.components.BawaalCapabilityMarquee
import com.example.ui.components.CosmicParticleField
import com.example.ui.components.DiyaChip
import com.example.ui.components.DiyaGroupedCard
import com.example.ui.components.DiyaIconBadge
import com.example.ui.components.DiyaInsetDivider
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaStatusBanner
import com.example.ui.components.DiyaTextField
import com.example.ui.components.FloatingMemoryShowcase
import com.example.ui.components.OrbVisualizer
import com.example.ui.components.UniverseOrbitRing
import com.example.ui.components.WhatsAppAutoSendMiniPreview
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import kotlinx.coroutines.delay

@Composable
fun OnboardingFlow(
    viewModel: DiyaViewModel,
    entryOverlayActive: Boolean = false,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val config by viewModel.config.collectAsState()
    val testResult by viewModel.serverTestState.collectAsState()
    val isTesting by viewModel.isTestingServer.collectAsState()
    val isSpeaking by viewModel.engineHub.isSpeaking.collectAsState()
    val accessibilityReady by DiyaAccessibilityService.isConnected.collectAsState()
    val notifReady by DiyaNotificationListener.isConnected.collectAsState()

    var stage by rememberSaveable { mutableIntStateOf(0) }
    var voiceMuted by rememberSaveable { mutableStateOf(false) }
    var introReplayNonce by remember { mutableIntStateOf(0) }
    var filmFinished by remember { mutableStateOf(false) }
    var pendingNextVoiceCue by remember { mutableStateOf(false) }

    val isEnglish = config.preferredLanguage.equals("English", ignoreCase = true)

    val introLinesHi = remember {
        listOf(
            "Sapne sab dekhte hain... par unhe awaaz, koi-koi deta hai.",
            "Shivam Baniya ki duniya mein... tumhari ek pukaar hi kaafi hai.",
            "Message hon, call hon, dhun ho ya koi nayi duniya... bas naam lo, aur jaadu dekho.",
            "Na intezaar... na rukawat... bas tum aur main.",
            "Main hoon Diya... Made by Shivam Baniya.",
        )
    }
    val introLinesEn = remember {
        listOf(
            "Everyone dreams in silence... very few give those dreams a voice.",
            "In Shivam Baniya's world... a single whisper awakens everything.",
            "Messages, calls, music, or entire worlds... just speak, and watch magic happen.",
            "No limits... no waiting... just you and me.",
            "I am Diya... Made by Shivam Baniya.",
        )
    }
    val lines = if (isEnglish) introLinesEn else introLinesHi
    var lineIndex by remember { mutableIntStateOf(0) }
    var showcaseIndex by remember { mutableIntStateOf(0) }
    var manualShowcaseOverride by remember { mutableStateOf<Int?>(null) }

    val introChips = remember(isEnglish) {
        if (isEnglish) {
            listOf(
                "WhatsApp" to 0,
                "Calls" to 1,
                "Music" to 2,
                "YouTube" to 2,
                "Alarms" to 3,
                "Reminders" to 3,
                "Phone Control" to 3,
            )
        } else {
            listOf(
                "WhatsApp" to 0,
                "Call" to 1,
                "Gaane" to 2,
                "YouTube" to 2,
                "Alarm" to 3,
                "Yaad dilana" to 3,
                "Phone chalana" to 3,
            )
        }
    }

    LaunchedEffect(voiceMuted, entryOverlayActive) {
        if (!voiceMuted && !entryOverlayActive) {
            viewModel.startIntroBed()
        } else if (voiceMuted) {
            viewModel.stopIntroBed()
            viewModel.engineHub.stopSpeaking()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopIntroBed()
            viewModel.engineHub.stopSpeaking()
        }
    }

    LaunchedEffect(stage, isEnglish, voiceMuted, introReplayNonce, entryOverlayActive) {
        if (entryOverlayActive) return@LaunchedEffect
        if (stage == 0) {
            lineIndex = 0
            showcaseIndex = 0
            manualShowcaseOverride = null
            filmFinished = false
            if (!voiceMuted) {
                viewModel.playOnboardingIntroVoice(isEnglish)
            }
            delay(if (isEnglish) 4300L else 3800L)
            lineIndex = 1
            delay(if (isEnglish) 5200L else 4800L)
            lineIndex = 2
            val slotMs = if (isEnglish) 2250L else 1950L
            for (slot in 0..3) {
                showcaseIndex = slot
                delay(slotMs)
            }
            lineIndex = 3
            delay(if (isEnglish) 4000L else 3800L)
            lineIndex = 4
            delay(if (isEnglish) 5400L else 5500L)
            filmFinished = true
        } else if (stage == 1 && !voiceMuted) {
            if (pendingNextVoiceCue) {
                pendingNextVoiceCue = false
                delay(1850L)
            }
            val hasKey = config.geminiApiKey.isNotBlank() || config.customServerUrl.isNotBlank()
            val cueRes = if (hasKey) {
                if (isEnglish) R.raw.onb_en_key_say else R.raw.onb_hi_key_have
            } else {
                if (isEnglish) R.raw.onb_en_key_need else R.raw.onb_hi_key_need
            }
            viewModel.playRawVoiceCue(cueRes)
        } else if (stage == 2 && !voiceMuted) {
            if (pendingNextVoiceCue) {
                pendingNextVoiceCue = false
                delay(1850L)
            }
            viewModel.playRawVoiceCue(
                if (isEnglish) R.raw.onb_en_perm_say else R.raw.onb_hi_perm_say,
            )
        } else if (stage == 3 && !voiceMuted) {
            if (pendingNextVoiceCue) {
                pendingNextVoiceCue = false
                delay(1850L)
            }
            viewModel.playRawVoiceCue(
                if (isEnglish) R.raw.onb_en_access_say else R.raw.onb_hi_access_say,
            )
        }
    }

    LaunchedEffect(testResult) {
        val res = testResult ?: return@LaunchedEffect
        if (stage == 1 && !voiceMuted) {
            if (res.success) {
                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_key_ok else R.raw.onb_hi_key_ok)
            } else {
                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_key_bad else R.raw.onb_hi_key_bad)
            }
        }
    }

    DiyaLuxuryBackdrop(imageAlpha = 0.80f) {
        CosmicParticleField(
            isSpeaking = isSpeaking,
            beatIndex = if (stage == 0) lineIndex else stage,
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(horizontal = DiyaTokens.ScreenPadding, vertical = 12.dp),
        ) {
            // Top bar: Language pills + Audio Mute + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("Auto", "Maithili", "Nepali", "Hindi", "English").forEach { lang ->
                        DiyaChip(
                            label = lang,
                            selected = config.preferredLanguage.equals(lang, ignoreCase = true),
                            onClick = { viewModel.saveIdentityAndVoice(preferredLanguage = lang) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (stage == 0 && filmFinished) {
                        IconButton(onClick = { introReplayNonce++ }) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = "Replay intro",
                                tint = DiyaGold,
                            )
                        }
                    }
                    IconButton(onClick = { voiceMuted = !voiceMuted }) {
                        Icon(
                            imageVector = if (voiceMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (voiceMuted) "Awaaz chalu karo" else "Awaaz band karo",
                            tint = DiyaTextSecondary,
                        )
                    }
                    TextButton(
                        onClick = {
                            if (!voiceMuted) {
                                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_key_skip else R.raw.onb_hi_key_skip)
                            }
                            viewModel.completeOnboarding()
                        },
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text(
                            text = if (isEnglish) "Skip" else "Chhodo",
                            style = MaterialTheme.typography.labelLarge,
                            color = DiyaGold,
                        )
                    }
                }
            }

            // Progress dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                repeat(4) { idx ->
                    Box(
                        modifier = Modifier
                            .size(width = if (stage == idx) 24.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (stage >= idx) DiyaGold else DiyaBorder),
                    )
                }
            }

            when (stage) {
                // STAGE 0: CINEMATIC 30s INTRO
                0 -> {
                    val activeShowcase = manualShowcaseOverride ?: showcaseIndex
                    val showFeatureCard = manualShowcaseOverride != null || lineIndex >= 2
                    val orbSizeScale = animateFloatAsState(
                        targetValue = when {
                            lineIndex == 0 && !isSpeaking -> 0.88f
                            lineIndex == 2 -> 0.90f
                            else -> 1f
                        },
                        animationSpec = tween(550, easing = FastOutSlowInEasing),
                        label = "orbIntroScale",
                    )

                    Spacer(Modifier.weight(0.28f))

                    Box(
                        modifier = Modifier.size(240.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        UniverseOrbitRing()
                        OrbVisualizer(
                            orbStyle = OrbStyle.MAYA_2047,
                            orbTheme = OrbTheme.NEON,
                            isListening = lineIndex == 3,
                            isSpeaking = isSpeaking,
                            isThinking = lineIndex == 0 || lineIndex == 4,
                            amplitude = if (isSpeaking) 0.78f else 0.24f,
                            size = 200.dp,
                            modifier = Modifier.graphicsLayer {
                                val s = orbSizeScale.value
                                scaleX = s
                                scaleY = s
                            },
                            onClick = {
                                if (!voiceMuted) viewModel.playRawVoiceCue(R.raw.intro_yes)
                            },
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = CircleShape,
                        color = DiyaGoldTint.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.65f)),
                    ) {
                        Text(
                            text = if (isEnglish) "Tap orb to awaken Diya" else "Diya ko jagane ke liye orb tap karo",
                            style = MaterialTheme.typography.labelSmall,
                            color = DiyaGold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "D  I  Y  A",
                        style = MaterialTheme.typography.displaySmall.copy(
                            letterSpacing = 7.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = DiyaGold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "MADE BY SHIVAM BANIYA.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 2.0.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = DiyaTextSecondary,
                    )

                    Spacer(Modifier.height(8.dp))
                    AnimatedContent(
                        targetState = lines[lineIndex.coerceIn(0, lines.lastIndex)],
                        transitionSpec = {
                            (fadeIn(tween(DiyaTokens.MotionDurationMs)) + slideInVertically { it / 6 }) togetherWith fadeOut(tween(150))
                        },
                        label = "introLine",
                    ) { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.titleLarge,
                            color = DiyaTextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    AnimatedContent(
                        targetState = when {
                            manualShowcaseOverride != null -> 2
                            lineIndex == 1 -> 1
                            lineIndex == 2 -> 2
                            lineIndex >= 3 -> 3
                            else -> 0
                        },
                        transitionSpec = {
                            (fadeIn(tween(DiyaTokens.MotionDurationMs)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(150))
                        },
                        label = "introSceneStage",
                        modifier = Modifier.fillMaxWidth(),
                    ) { scene ->
                        when (scene) {
                            1 -> FloatingMemoryShowcase(isEnglish = isEnglish)
                            2 -> Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                AnimatedActionShowcaseCard(
                                    showcaseIndex = activeShowcase,
                                    isEnglish = isEnglish,
                                )
                                BawaalCapabilityMarquee(isEnglish = isEnglish)
                            }
                            3 -> Surface(
                                shape = RoundedCornerShape(DiyaTokens.CardRadius),
                                color = DiyaSurface,
                                border = BorderStroke(1.dp, DiyaBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    DiyaIconBadge(icon = Icons.Rounded.AllInclusive, statusTint = DiyaSuccess)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isEnglish) "Smart Companion • Made by Shivam Baniya" else "Smart Saathi • Made by Shivam Baniya",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = DiyaTextPrimary,
                                        )
                                        Text(
                                            text = if (isEnglish) "WhatsApp, calls, music, websites — all by voice" else "WhatsApp, calls, gaane, websites — bas ek awaaz",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DiyaTextSecondary,
                                        )
                                    }
                                }
                            }
                            else -> Spacer(Modifier.height(10.dp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        introChips.forEach { (cap, cardIdx) ->
                            val highlighted = showFeatureCard && activeShowcase == cardIdx
                            DiyaChip(
                                label = cap,
                                selected = highlighted,
                                onClick = {
                                    viewModel.playSfx(R.raw.sfx_button_tap)
                                    manualShowcaseOverride = cardIdx
                                },
                            )
                        }
                    }

                    Spacer(Modifier.weight(0.55f))

                    if (!filmFinished) {
                        Text(
                            text = if (isEnglish) "🎤 Diya is introducing herself..." else "🎤 Diya apna introduction de rahi hai...",
                            style = MaterialTheme.typography.bodySmall,
                            color = DiyaGold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        )
                    }

                    DiyaPrimaryButton(
                        text = if (isEnglish) "Enter Diya" else "Aage chalo",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        enabled = filmFinished,
                        onClick = {
                            viewModel.playSfx(R.raw.sfx_button_tap)
                            if (!voiceMuted) {
                                pendingNextVoiceCue = true
                                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_next_go else R.raw.onb_hi_next_go)
                            }
                            viewModel.clearTestResult()
                            stage = 1
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_next_0"),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                // STAGE 1: APNI GEMINI KEY DAALO
                1 -> {
                    var apiKeyInput by rememberSaveable { mutableStateOf(config.geminiApiKey) }
                    var showKeyPlain by remember { mutableStateOf(false) }
                    var showCustomSection by rememberSaveable { mutableStateOf(false) }
                    var customUrl by rememberSaveable { mutableStateOf(config.customServerUrl) }
                    var customKey by rememberSaveable { mutableStateOf(config.customServerApiKey) }
                    var customModel by rememberSaveable { mutableStateOf(config.customServerModel) }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DiyaIconBadge(icon = Icons.Rounded.Key, active = true)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isEnglish) "Add your Gemini key" else "Apni Gemini key daalo",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = DiyaTextPrimary,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (isEnglish) {
                                        "Her voice and brain run on Google Gemini. Free key, takes about a minute."
                                    } else {
                                        "Diya ki awaaz aur dimaag Google ke Gemini par chalte hain. Key free hai."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextSecondary,
                                )
                            }
                        }

                        DiyaGroupedCard {
                            Column(
                                modifier = Modifier.padding(DiyaTokens.CardPadding),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (isEnglish) "How to get a free key:" else "Free key kaise milegi:",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = DiyaGold,
                                )
                                Text(
                                    text = if (isEnglish) "1. Tap 'Free Key' below to open Google AI Studio." else "1. Neeche 'Free Key' dabao — Google AI Studio khulega.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextSecondary,
                                )
                                Text(
                                    text = if (isEnglish) "2. Sign in with Google, tap 'Create API key' & Copy." else "2. Google se sign in karo, 'Create API key' dabao aur Copy karo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextSecondary,
                                )
                                Text(
                                    text = if (isEnglish) "3. Come back here and tap the Paste icon." else "3. Yahan wapas aao aur Paste icon dabao.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextSecondary,
                                )
                            }
                        }

                        DiyaGroupedCard {
                            Column(
                                modifier = Modifier.padding(DiyaTokens.CardPadding),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                DiyaTextField(
                                    value = apiKeyInput,
                                    onValueChange = {
                                        apiKeyInput = it
                                        viewModel.clearTestResult()
                                    },
                                    label = "Gemini API Key",
                                    placeholder = if (isEnglish) "Paste your key here" else "Apni key yahan daalo",
                                    singleLine = true,
                                    visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { showKeyPlain = !showKeyPlain }) {
                                                Icon(
                                                    imageVector = if (showKeyPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = "Toggle key visibility",
                                                    tint = DiyaTextSecondary,
                                                )
                                            }
                                            IconButton(onClick = {
                                                clipboard.getText()?.text?.let { apiKeyInput = it.trim() }
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentPaste,
                                                    contentDescription = "Paste key",
                                                    tint = DiyaTextSecondary,
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_gemini_key_input"),
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    DiyaSecondaryButton(
                                        text = "Free Key",
                                        icon = Icons.Rounded.OpenInNew,
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")),
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    DiyaPrimaryButton(
                                        text = "Test Key",
                                        loading = isTesting,
                                        enabled = apiKeyInput.isNotBlank() && !isTesting,
                                        onClick = {
                                            viewModel.saveGeminiApiKey(apiKeyInput)
                                            viewModel.testGeminiApiKey(apiKeyInput)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("onboarding_test_key_button"),
                                    )
                                }

                                Text(
                                    text = if (isEnglish) "Your key stays encrypted on this phone and is never shared."
                                    else "Key free hai — ye sirf tumhare phone par safe rehti hai.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextTertiary,
                                )

                                testResult?.let { res ->
                                    DiyaStatusBanner(text = res.message, isError = !res.success)
                                }
                            }
                        }

                        DiyaGroupedCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showCustomSection = !showCustomSection }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Custom Server / OpenRouter / Groq lagana hai?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DiyaTextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (showCustomSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = DiyaTextSecondary,
                                )
                            }

                            AnimatedVisibility(visible = showCustomSection) {
                                Column {
                                    DiyaInsetDivider(insetStart = false)
                                    Column(
                                        modifier = Modifier.padding(DiyaTokens.CardPadding),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        DiyaTextField(
                                            value = customUrl,
                                            onValueChange = { customUrl = it },
                                            label = "Server Base URL (e.g. https://openrouter.ai/api/v1)",
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        DiyaTextField(
                                            value = customModel,
                                            onValueChange = { customModel = it },
                                            label = "Model ID",
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        DiyaTextField(
                                            value = customKey,
                                            onValueChange = { customKey = it },
                                            label = "Server / OpenRouter API Key",
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    DiyaPrimaryButton(
                        text = if (apiKeyInput.isNotBlank() || customUrl.isNotBlank()) {
                            if (isEnglish) "Save & Continue" else "Save karke aage badho"
                        } else {
                            if (isEnglish) "Continue with Built-in Cloud" else "Built-in Cloud se aage badho"
                        },
                        onClick = {
                            viewModel.playSfx(R.raw.sfx_button_tap)
                            if (showCustomSection && customUrl.isNotBlank()) {
                                viewModel.saveProviderConfig(
                                    provider = AiProviderPreset.CUSTOM_SERVER,
                                    geminiKey = apiKeyInput,
                                    serverUrl = customUrl,
                                    serverPath = "/chat/completions",
                                    serverModel = customModel,
                                    serverKey = customKey,
                                    serverFormat = CustomServerFormat.OPENAI,
                                )
                            } else if (apiKeyInput.isNotBlank()) {
                                viewModel.saveGeminiApiKey(apiKeyInput)
                            } else {
                                viewModel.saveProviderConfig(
                                    provider = AiProviderPreset.FIREBASE_CLOUD,
                                    geminiKey = "",
                                    serverUrl = "",
                                    serverPath = "",
                                    serverModel = "",
                                    serverKey = "",
                                    serverFormat = CustomServerFormat.OPENAI,
                                )
                            }
                            if (!voiceMuted) {
                                pendingNextVoiceCue = true
                                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_next_go else R.raw.onb_hi_next_go)
                            }
                            stage = 2
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_next_1"),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                // STAGE 2: PERMISSIONS
                2 -> {
                    var micGranted by remember {
                        mutableStateOf(
                            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                        )
                    }
                    var contactsGranted by remember {
                        mutableStateOf(
                            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED,
                        )
                    }

                    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                        micGranted = granted
                        if (!voiceMuted) {
                            if (granted) {
                                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_perm_done else R.raw.onb_hi_perm_done)
                            } else {
                                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_perm_mic_no else R.raw.onb_hi_perm_mic_no)
                            }
                        }
                    }
                    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                        contactsGranted = it
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isEnglish) "Let Diya use your phone" else "Diya ko apna phone use karne do",
                            style = MaterialTheme.typography.headlineMedium,
                            color = DiyaTextPrimary,
                        )
                        Text(
                            text = if (isEnglish) "Microphone is required to talk. Contacts and Notifications let her send WhatsApp voice notes & read messages."
                            else "Sirf microphone zaroori hai; baaki se wo WhatsApp voice note bhej payegi aur messages padh payegi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DiyaTextSecondary,
                        )

                        DiyaGroupedCard {
                            PermissionRowCard(
                                icon = Icons.Rounded.Mic,
                                title = if (isEnglish) "Microphone (Required)" else "Microphone (Zaroori)",
                                subtitle = if (isEnglish) "So you can talk to Diya" else "Taaki tum Diya se baat kar sako",
                                granted = micGranted,
                                onAllow = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            )
                            DiyaInsetDivider(insetStart = true)
                            PermissionRowCard(
                                icon = Icons.Rounded.Contacts,
                                title = "Contacts",
                                subtitle = if (isEnglish) "Say a name and she'll find the number" else "Naam bol kar WhatsApp voice note ya call bhejne ke liye",
                                granted = contactsGranted,
                                onAllow = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
                            )
                            DiyaInsetDivider(insetStart = true)
                            PermissionRowCard(
                                icon = Icons.Rounded.NotificationsActive,
                                title = if (isEnglish) "Notification Access" else "Notification access",
                                subtitle = if (isEnglish) "To read WhatsApp messages & reply" else "WhatsApp messages padhne aur auto-reply ke liye",
                                granted = notifReady,
                                onAllow = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    }
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    DiyaPrimaryButton(
                        text = if (isEnglish) "Continue" else "Aage badho",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        onClick = {
                            viewModel.playSfx(R.raw.sfx_button_tap)
                            if (!voiceMuted) {
                                pendingNextVoiceCue = true
                                viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_next_go else R.raw.onb_hi_next_go)
                            }
                            stage = 3
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_next_2"),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                // STAGE 3: ACCESSIBILITY + RESTRICTED SETTINGS VOICE GUIDE
                else -> {
                    var showRestrictedGuide by remember { mutableStateOf(false) }

                    LaunchedEffect(accessibilityReady) {
                        if (accessibilityReady && !voiceMuted) {
                            viewModel.playRawVoiceCue(if (isEnglish) R.raw.onb_en_access_done else R.raw.onb_hi_access_done)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isEnglish) "Keep Diya alive & hands-free" else "Khud kaam karne ki shakti",
                            style = MaterialTheme.typography.headlineMedium,
                            color = DiyaTextPrimary,
                        )
                        Text(
                            text = if (isEnglish) "Turn on Accessibility so she can auto-send WhatsApp voice notes, tap buttons, and read your screen."
                            else "Accessibility on karoge to Diya WhatsApp pe khud contact chun kar voice note aur message bhej payegi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DiyaTextSecondary,
                        )

                        DiyaGroupedCard {
                            PermissionRowCard(
                                icon = Icons.Rounded.TouchApp,
                                title = "Accessibility service",
                                subtitle = if (accessibilityReady) "Active — Diya can control WhatsApp & apps" else "List me 'Diya' ON karein",
                                granted = accessibilityReady,
                                onAllow = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                },
                            )
                        }

                        WhatsAppAutoSendMiniPreview(
                            accessibilityReady = accessibilityReady,
                            isEnglish = isEnglish,
                        )

                        DiyaGroupedCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showRestrictedGuide = !showRestrictedGuide
                                        if (showRestrictedGuide && !voiceMuted) {
                                            viewModel.playRawVoiceCue(
                                                if (isEnglish) R.raw.onb_en_restricted_help else R.raw.onb_hi_restricted_help,
                                            )
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "'Restricted setting' likha aaye to kaise theek karein?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DiyaGold,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (showRestrictedGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = DiyaGold,
                                )
                            }

                            AnimatedVisibility(visible = showRestrictedGuide) {
                                Column {
                                    DiyaInsetDivider(insetStart = false)
                                    Column(
                                        modifier = Modifier.padding(DiyaTokens.CardPadding),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text("1. Neeche 'App info kholo' dabao.", style = MaterialTheme.typography.bodySmall, color = DiyaTextSecondary)
                                        Text("2. Upar right me teen dot (⋮) dabao.", style = MaterialTheme.typography.bodySmall, color = DiyaTextSecondary)
                                        Text("3. 'Allow restricted settings' chuno.", style = MaterialTheme.typography.bodySmall, color = DiyaTextSecondary)
                                        Text("4. Wapas aa ke Accessibility switch ON karo.", style = MaterialTheme.typography.bodySmall, color = DiyaTextSecondary)
                                        Spacer(Modifier.height(4.dp))
                                        DiyaSecondaryButton(
                                            text = "App info kholo",
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                            data = Uri.fromParts("package", context.packageName, null)
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    DiyaPrimaryButton(
                        text = if (isEnglish) "Done — Go to Home" else "Ho gaya — Home par jao",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = { viewModel.completeOnboarding() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_finish_button"),
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAllow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DiyaIconBadge(
            icon = icon,
            active = !granted,
            statusTint = if (granted) DiyaSuccess else null,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = DiyaTextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (granted) DiyaSuccess else DiyaTextSecondary)
        }
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Allowed",
                tint = DiyaSuccess,
                modifier = Modifier.size(22.dp),
            )
        } else {
            Surface(
                shape = RoundedCornerShape(DiyaTokens.ChipRadius),
                color = DiyaGoldTint,
                border = BorderStroke(1.dp, DiyaGoldBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(DiyaTokens.ChipRadius))
                    .clickable(onClick = onAllow),
            ) {
                Text(
                    text = "Allow",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = DiyaGold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}
