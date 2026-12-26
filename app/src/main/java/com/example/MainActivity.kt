package com.example

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.DiyaAiEngine
import com.example.ai.configureAppCheck
import com.example.automation.DiyaActionExecutor
import com.example.data.DiyaRepository
import com.example.data.LocalServerPreferences
import com.example.data.WebStack
import com.example.engines.NativeEngineHub
import com.example.ui.DiyaViewModel
import com.example.ui.components.DiyaSignatureEntryOverlay
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MemoryTasksScreen
import com.example.ui.screens.OnboardingFlow
import com.example.ui.screens.SettingsHubScreen
import androidx.compose.ui.draw.shadow
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaDividerColor
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaShadowWarm
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTheme
import com.example.ui.theme.DiyaTokens
import com.example.voice.DiyaAssistantHelper
import com.example.voice.DiyaForegroundService
import com.example.voice.ReminderReceiver
import com.google.firebase.firestore.FirebaseFirestore
import java.lang.ref.WeakReference

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat"
const val ROUTE_MEMORY = "memory"
const val ROUTE_SETTINGS = "settings"

private data class DiyaNavDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
)

private val DIYA_DESTINATIONS = listOf(
    DiyaNavDestination(ROUTE_HOME, R.string.nav_home, Icons.Rounded.AutoAwesome, "nav_home"),
    DiyaNavDestination(ROUTE_CHAT, R.string.nav_chat, Icons.Rounded.ChatBubbleOutline, "nav_chat"),
    DiyaNavDestination(ROUTE_MEMORY, R.string.nav_memory, Icons.Rounded.Psychology, "nav_memory"),
    DiyaNavDestination(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, "nav_settings"),
)

class MainActivity : ComponentActivity() {
    private var wakeupLaunchToken by mutableLongStateOf(0L)
    private var assistLaunchToken by mutableLongStateOf(0L)
    private var autoWebRequest by mutableStateOf<Triple<String, String, Long>?>(null)
    private var sharedVideoRequest by mutableStateOf<Pair<String, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Allow Diya to appear and wake immediately when launched via Power Button over Lock Screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Mandatory Step 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)
        processLaunchIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        setContent {
            DiyaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    DiyaRoot(
                        wakeupLaunchToken = wakeupLaunchToken,
                        assistLaunchToken = assistLaunchToken,
                        autoWebRequest = autoWebRequest,
                        onConsumedAutoWeb = { autoWebRequest = null },
                        sharedVideoRequest = sharedVideoRequest,
                        onConsumedSharedVideo = { sharedVideoRequest = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DiyaForegroundService.setUiForeground(true)
        DiyaActionExecutor.activeActivityRef = WeakReference(this)
    }

    override fun onPause() {
        DiyaForegroundService.setUiForeground(false)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        processLaunchIntent(intent)
    }

    private fun processLaunchIntent(launchIntent: Intent?) {
        launchIntent ?: return
        if (launchIntent.getBooleanExtra(ReminderReceiver.EXTRA_TRIGGER_WAKEUP_ANALYSIS, false)) {
            wakeupLaunchToken = System.currentTimeMillis()
        }
        val isAssistAction = launchIntent.action == Intent.ACTION_ASSIST ||
            launchIntent.action == "android.intent.action.VOICE_ASSIST" ||
            launchIntent.getBooleanExtra(DiyaAssistantHelper.EXTRA_ASSIST_TRIGGER, false)
        if (isAssistAction) {
            assistLaunchToken = System.currentTimeMillis()
        }
        val webPrompt = launchIntent.getStringExtra(DiyaAssistantHelper.EXTRA_AUTO_WEB_PROMPT)
        if (!webPrompt.isNullOrBlank()) {
            val stack = launchIntent.getStringExtra(DiyaAssistantHelper.EXTRA_AUTO_WEB_STACK) ?: "HTML"
            autoWebRequest = Triple(webPrompt, stack, System.currentTimeMillis())
            launchIntent.removeExtra(DiyaAssistantHelper.EXTRA_AUTO_WEB_PROMPT)
        }
        if (launchIntent.action == Intent.ACTION_SEND && launchIntent.type == "text/plain") {
            val sharedText = launchIntent.getStringExtra(Intent.EXTRA_TEXT)
            val extractedUrl = com.example.media.DiyaVideoDownloader.extractBestVideoUrl(sharedText)
            if (!extractedUrl.isNullOrBlank()) {
                sharedVideoRequest = extractedUrl to System.currentTimeMillis()
                launchIntent.removeExtra(Intent.EXTRA_TEXT)
            }
        }
    }
}

@Composable
private fun DiyaRoot(
    wakeupLaunchToken: Long,
    assistLaunchToken: Long,
    autoWebRequest: Triple<String, String, Long>?,
    onConsumedAutoWeb: () -> Unit,
    sharedVideoRequest: Pair<String, Long>?,
    onConsumedSharedVideo: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: DiyaViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val engineHub = NativeEngineHub(app)
                DiyaViewModel(
                    repository = DiyaRepository(db),
                    aiEngine = DiyaAiEngine(),
                    engineHub = engineHub,
                    actionExecutor = DiyaActionExecutor(app, engineHub),
                    localPrefs = LocalServerPreferences(app),
                    appContext = app,
                )
            }
        },
    )

    val screenRecordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        viewModel.onScreenCapturePermissionResult(res.resultCode, res.data)
    }

    LaunchedEffect(Unit) {
        viewModel.screenRecordPermissionEvents.collect {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            runCatching { screenRecordLauncher.launch(mpm.createScreenCaptureIntent()) }
        }
    }

    LaunchedEffect(wakeupLaunchToken) {
        if (wakeupLaunchToken > 0L) {
            viewModel.runWakeupBriefingAndSpeak()
        }
    }

    LaunchedEffect(assistLaunchToken) {
        if (assistLaunchToken > 0L) {
            viewModel.triggerAssistActivation()
        }
    }

    LaunchedEffect(autoWebRequest) {
        autoWebRequest?.let { (prompt, stackRaw, _) ->
            onConsumedAutoWeb()
            viewModel.navigateToTab(ROUTE_HOME)
            viewModel.generateOrEditWebProject(
                prompt = prompt,
                stack = WebStack.safeFrom(stackRaw),
                isEdit = false,
            )
        }
    }

    LaunchedEffect(sharedVideoRequest) {
        sharedVideoRequest?.let { (url, _) ->
            onConsumedSharedVideo()
            viewModel.navigateToTab(ROUTE_HOME)
            viewModel.openVideoDownloader(prefillUrl = url, autoAnalyze = true)
        }
    }

    val config by viewModel.config.collectAsState()
    // 0 = Liquid Gold-Silk Lotus ("Diya • Made by Shivam Baniya.")
    // 1 = Dedicated Animated Creator Reveal (Shivam Baniya cutout portrait)
    // 2 = Live App (OnboardingFlow or DiyaMainShell)
    var entryPhase by remember { mutableStateOf(0) }
    var mountCreatorUnderlay by remember { mutableStateOf(false) }
    var mountMainUnderlay by remember { mutableStateOf(false) }

    // Keep crisp dark obsidian system bar icons on the porcelain white & gold canvas
    val activity = context as? ComponentActivity
    LaunchedEffect(entryPhase) {
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
            controller.isAppearanceLightNavigationBars = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Mount main app / onboarding ONLY right before Creator Reveal exits so hidden
        // infinite animations and backdrops never steal frames from Act 1 / Act 2!
        if (entryPhase >= 2 || mountMainUnderlay) {
            if (!config.onboardingCompleted) {
                OnboardingFlow(
                    viewModel = viewModel,
                    entryOverlayActive = entryPhase < 2,
                )
            } else {
                DiyaMainShell(viewModel = viewModel)
            }
        }

        // Act 2 mounts just as Act 1's silk doors start parting so reveal is seamless with zero idle cost
        if (entryPhase == 1 || (entryPhase == 0 && mountCreatorUnderlay)) {
            com.example.ui.components.CreatorRevealScreen(
                active = entryPhase == 1,
                onAppear = {
                    viewModel.playEntrySoundscape(R.raw.creator_reveal_boom)
                },
                onExiting = {
                    mountMainUnderlay = true
                },
                onFinished = {
                    entryPhase = 2
                },
            )
        }

        // Act 1: Liquid Gold-Silk Lotus Awakening with Shivam circular logo badge
        if (entryPhase == 0) {
            DiyaSignatureEntryOverlay(
                assistantName = config.assistantName,
                onEntryStart = {
                    viewModel.playEntrySoundscape(R.raw.diya_signature_entry)
                },
                onWordmarkReveal = {
                    viewModel.playEntrySignatureVoiceIfReady()
                },
                onDoorsOpening = {
                    mountCreatorUnderlay = true
                },
                onSkipAudio = {
                    viewModel.stopEntrySoundscape()
                    viewModel.engineHub.stopSpeaking()
                },
                onFinished = {
                    mountCreatorUnderlay = true
                    entryPhase = 1
                },
            )
        }
    }
}

@Composable
private fun DiyaMainShell(viewModel: DiyaViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var openApiKeySheet by remember { mutableStateOf(false) }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onResumeCheckPendingInstall()
                    viewModel.inspectClipboardForVideoLink()
                }
                Lifecycle.Event.ON_STOP -> viewModel.stopLiveSession()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val updateStatus by viewModel.updateStatus.collectAsState()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsState()
    if (showUpdateDialog) {
        com.example.ui.components.DiyaAppUpdateDialog(
            status = updateStatus,
            onStartDownload = { viewModel.startAppUpdateDownload(it) },
            onCancelDownload = { viewModel.cancelAppUpdateDownload() },
            onInstallNow = { viewModel.installDownloadedUpdate() },
            onOpenPermissionSettings = { viewModel.openUnknownAppsPermission() },
            onCheckAgain = { viewModel.checkForAppUpdate(manual = true) },
            onDismiss = {
                viewModel.dismissUpdateDialogByUser()
            },
        )
    }

    LaunchedEffect(Unit) {
        viewModel.navigationEvents.collect { route ->
            navigateTo(route)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = DiyaSurface,
                ) {
                    DIYA_DESTINATIONS.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                            label = {
                                Text(
                                    stringResource(dest.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = DiyaGoldDeep,
                                selectedTextColor = DiyaGoldDeep,
                                indicatorColor = DiyaGoldTint,
                                unselectedIconColor = DiyaTextTertiary,
                                unselectedTextColor = DiyaTextTertiary,
                            ),
                            modifier = Modifier.testTag(dest.testTag),
                        )
                    }
                }
                Scaffold(
                    containerColor = DiyaBackground,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier.weight(1f),
                ) { innerPadding ->
                    DiyaNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        openApiKeySheet = openApiKeySheet,
                        onConsumedApiSheet = { openApiKeySheet = false },
                        onOpenSettings = { navigateTo(ROUTE_SETTINGS) },
                        onOpenChat = { navigateTo(ROUTE_CHAT) },
                        onOpenMemory = { navigateTo(ROUTE_MEMORY) },
                        onOpenApiKeySettings = {
                            openApiKeySheet = true
                            navigateTo(ROUTE_SETTINGS)
                        },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = DiyaBackground,
                bottomBar = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Transparent)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = DiyaSurface.copy(alpha = 0.97f),
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(30.dp),
                                    ambientColor = DiyaShadowWarm.copy(alpha = 0.25f),
                                    spotColor = DiyaShadowWarm.copy(alpha = 0.28f),
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DIYA_DESTINATIONS.forEach { dest ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                    val pillBg by androidx.compose.animation.animateColorAsState(
                                        targetValue = if (selected) DiyaGoldTint else Color.Transparent,
                                        animationSpec = tween(220),
                                        label = "navPillBg",
                                    )
                                    val contentTint by androidx.compose.animation.animateColorAsState(
                                        targetValue = if (selected) DiyaGoldDeep else DiyaTextTertiary,
                                        animationSpec = tween(220),
                                        label = "navTint",
                                    )
                                    Surface(
                                        onClick = { navigateTo(dest.route) },
                                        shape = RoundedCornerShape(22.dp),
                                        color = pillBg,
                                        border = if (selected) BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.85f)) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .padding(horizontal = 3.dp)
                                            .testTag(dest.testTag),
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            Icon(
                                                imageVector = dest.icon,
                                                contentDescription = stringResource(dest.labelRes),
                                                tint = contentTint,
                                                modifier = Modifier.size(21.dp),
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = stringResource(dest.labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = contentTint,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                DiyaNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    openApiKeySheet = openApiKeySheet,
                    onConsumedApiSheet = { openApiKeySheet = false },
                    onOpenSettings = { navigateTo(ROUTE_SETTINGS) },
                    onOpenChat = { navigateTo(ROUTE_CHAT) },
                    onOpenMemory = { navigateTo(ROUTE_MEMORY) },
                    onOpenApiKeySettings = {
                        openApiKeySheet = true
                        navigateTo(ROUTE_SETTINGS)
                    },
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun DiyaNavHost(
    navController: NavHostController,
    viewModel: DiyaViewModel,
    openApiKeySheet: Boolean,
    onConsumedApiSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenApiKeySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
        enterTransition = { fadeIn(animationSpec = tween(DiyaTokens.MotionDurationMs)) },
        exitTransition = { fadeOut(animationSpec = tween(DiyaTokens.MotionDurationMs)) },
        popEnterTransition = { fadeIn(animationSpec = tween(DiyaTokens.MotionDurationMs)) },
        popExitTransition = { fadeOut(animationSpec = tween(DiyaTokens.MotionDurationMs)) },
        modifier = modifier.fillMaxSize(),
    ) {
        composable(ROUTE_HOME) {
            HomeScreen(
                viewModel = viewModel,
                onOpenSettings = onOpenSettings,
                onOpenApiKeySettings = onOpenApiKeySettings,
                onOpenChat = onOpenChat,
                onOpenMemory = onOpenMemory,
            )
        }
        composable(ROUTE_CHAT) { ChatScreen(viewModel) }
        composable(ROUTE_MEMORY) { MemoryTasksScreen(viewModel) }
        composable(ROUTE_SETTINGS) {
            SettingsHubScreen(
                viewModel = viewModel,
                openApiDialogInitially = openApiKeySheet,
                onConsumedInitialApiDialog = onConsumedApiSheet,
            )
        }
    }
}
