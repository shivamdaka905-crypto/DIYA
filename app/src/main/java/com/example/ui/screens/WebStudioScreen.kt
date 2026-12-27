package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.WebBuildProgress
import com.example.data.WebProject
import com.example.data.WebStack
import com.example.ui.DiyaViewModel
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaErrorTint
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.JetBrainsMonoFont
import java.io.File
import java.util.Locale

private enum class StudioViewMode {
    PREVIEW,
    CODE,
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebStudioScreen(
    viewModel: DiyaViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val webProjects by viewModel.webProjects.collectAsState()
    val activeProject by viewModel.activeWebProject.collectAsState()
    val isGenerating by viewModel.isGeneratingWeb.collectAsState()
    val buildProgress by viewModel.webBuildProgress.collectAsState()
    val buildError by viewModel.webBuildError.collectAsState()

    val isEditableProject = activeProject != null && activeProject?.id != "default_omni_ai"
    var selectedStack by remember(activeProject?.id) {
        mutableStateOf(activeProject?.stack?.let { WebStack.safeFrom(it) } ?: WebStack.HTML)
    }
    var promptInput by remember { mutableStateOf("") }
    var lastSubmittedPrompt by remember { mutableStateOf("") }
    var forceNewSite by remember(activeProject?.id) { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(StudioViewMode.PREVIEW) }
    var selectedFileIndex by remember(activeProject?.id) { mutableIntStateOf(0) }
    var consoleError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var showSavedSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val effectiveIsEdit = isEditableProject && !forceNewSite

    LaunchedEffect(buildProgress.active) {
        if (buildProgress.active) {
            viewMode = StudioViewMode.PREVIEW
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    fun submitPrompt(overridePrompt: String? = null) {
        val text = (overridePrompt ?: promptInput).trim()
        if (text.isEmpty() || isGenerating) return
        focusManager.clearFocus()
        consoleError = null
        lastSubmittedPrompt = text
        viewModel.generateOrEditWebProject(
            prompt = text,
            stack = selectedStack,
            isEdit = effectiveIsEdit,
        )
        if (overridePrompt == null) promptInput = ""
        viewMode = StudioViewMode.PREVIEW
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (viewMode == StudioViewMode.CODE) DiyaObsidian else DiyaBackground)
                .statusBarsPadding(),
        ) {
            // 1) FULL-SCREEN CANVAS (Preview OR Code OR Building OR Empty)
            val proj = activeProject
            when {
                buildProgress.active || isGenerating -> {
                    WebBuildMatrixOverlay(progress = buildProgress)
                }

                viewMode == StudioViewMode.CODE -> {
                    val files = proj?.files.orEmpty()
                    if (files.isEmpty()) {
                        EmptyFullScreenCanvas(
                            title = "Build something first",
                            subtitle = "Enter a prompt below — your source code will appear here in full screen.",
                            onPickStarter = { label, stack ->
                                selectedStack = stack
                                promptInput = label
                            },
                        )
                    } else {
                        val safeIdx = selectedFileIndex.coerceIn(0, files.lastIndex)
                        val currentFile = files[safeIdx]
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(DiyaObsidian)
                                .padding(top = 64.dp, bottom = 112.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                files.forEachIndexed { idx, fileItem ->
                                    val selected = safeIdx == idx
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (selected) DiyaGoldTint else Color(0xFF1F232E),
                                        border = BorderStroke(1.dp, if (selected) DiyaGoldBright else Color(0xFF2E3444)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clickable { selectedFileIndex = idx },
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                        ) {
                                            Text(
                                                text = fileItem.path,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) DiyaGoldDeep else Color(0xFFDDE1EA),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = DiyaObsidian,
                                    border = BorderStroke(1.dp, DiyaGoldBright.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText(currentFile.path, currentFile.content))
                                            Toast.makeText(context, "${currentFile.path} copied!", Toast.LENGTH_SHORT).show()
                                        }
                                        .testTag("web_code_copy_btn"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", tint = DiyaGoldBright, modifier = Modifier.size(16.dp))
                                        Text("Copy", style = MaterialTheme.typography.labelMedium, color = DiyaGoldBright)
                                    }
                                }
                            }

                            val lineCount = remember(currentFile.content) { currentFile.content.lines().size }
                            val kbSize = remember(currentFile.content) {
                                String.format(Locale.US, "%.1f KB", currentFile.content.toByteArray().size / 1024f)
                            }
                            Text(
                                text = "${currentFile.path}  •  $lineCount lines  •  $kbSize",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9EA6B8),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                            HorizontalDivider(color = Color(0xFF232836))
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = currentFile.content,
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = Color(0xFFF3EFE6),
                                )
                            }
                        }
                    }
                }

                proj == null -> {
                    EmptyFullScreenCanvas(
                        title = "Build something amazing",
                        subtitle = "Describe what you want below to launch a live full-screen preview.",
                        onPickStarter = { prompt, stack ->
                            selectedStack = stack
                            promptInput = prompt
                        },
                    )
                }

                else -> {
                    // Full-screen Live Preview WebView (kept smooth with hardware layer + safe reload key)
                    val renderedKey = remember(proj.id, proj.updatedAtMillis, reloadNonce) {
                        "${proj.id}_${proj.updatedAtMillis}_$reloadNonce"
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                                        handleWebViewDownload(ctx, url, contentDisposition, mimeType)
                                    }
                                    webViewClient = WebViewClient()
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                            if (msg?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                                consoleError = msg.message()
                                            }
                                            return super.onConsoleMessage(msg)
                                        }
                                    }
                                    tag = renderedKey
                                    loadDataWithBaseURL("https://diya.studio/", proj.previewHtml, "text/html", "UTF-8", null)
                                    webViewRef = this
                                }
                            },
                            update = { wv ->
                                webViewRef = wv
                                if (wv.tag != renderedKey) {
                                    wv.tag = renderedKey
                                    wv.loadDataWithBaseURL("https://diya.studio/", proj.previewHtml, "text/html", "UTF-8", null)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 86.dp),
                        )

                        AnimatedVisibility(
                            visible = !consoleError.isNullOrBlank(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 12.dp, vertical = 104.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = DiyaErrorTint,
                                border = BorderStroke(1.dp, DiyaError.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "JS: ${consoleError.orEmpty()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DiyaError,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { consoleError = null }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = DiyaError, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2) MINIMAL FLOATING TOP-LEFT ACTION PILLS
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingIconPill(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close Studio",
                    onClick = onDismiss,
                    darkSurface = viewMode == StudioViewMode.CODE,
                    modifier = Modifier.testTag("web_studio_close"),
                )
                FloatingIconPill(
                    icon = Icons.Rounded.FolderOpen,
                    contentDescription = "Saved Projects (${webProjects.size})",
                    onClick = { showSavedSheet = true },
                    darkSurface = viewMode == StudioViewMode.CODE,
                    modifier = Modifier.testTag("web_studio_saved_btn"),
                )
                if (proj != null) {
                    FloatingIconPill(
                        icon = Icons.Rounded.Add,
                        contentDescription = "New Project",
                        onClick = {
                            promptInput = ""
                            consoleError = null
                            viewMode = StudioViewMode.PREVIEW
                            viewModel.selectWebProject(null)
                        },
                        darkSurface = viewMode == StudioViewMode.CODE,
                        modifier = Modifier.testTag("web_studio_new_btn"),
                    )
                    FloatingIconPill(
                        icon = Icons.Rounded.Download,
                        contentDescription = "Download Project",
                        onClick = { saveWebProjectToDownloads(context, proj) },
                        darkSurface = viewMode == StudioViewMode.CODE,
                        modifier = Modifier.testTag("web_studio_download_btn"),
                    )
                    FloatingIconPill(
                        icon = Icons.Rounded.Share,
                        contentDescription = "Share HTML",
                        onClick = { shareWebProjectHtml(context, proj) },
                        darkSurface = viewMode == StudioViewMode.CODE,
                    )
                    if (viewMode == StudioViewMode.PREVIEW) {
                        FloatingIconPill(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Reload Preview",
                            onClick = {
                                consoleError = null
                                reloadNonce++
                            },
                            darkSurface = false,
                        )
                    }
                }
            }

            // 3) FLOATING TOP-RIGHT STACKED BUTTONS: CODE directly ABOVE PREVIEW
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                FloatingModePill(
                    label = "Code",
                    icon = Icons.Rounded.Code,
                    active = viewMode == StudioViewMode.CODE,
                    onClick = { viewMode = StudioViewMode.CODE },
                    modifier = Modifier.testTag("web_studio_code_btn"),
                )
                FloatingModePill(
                    label = "Preview",
                    icon = Icons.Rounded.Web,
                    active = viewMode == StudioViewMode.PREVIEW,
                    onClick = { viewMode = StudioViewMode.PREVIEW },
                    modifier = Modifier.testTag("web_studio_preview_btn"),
                )
            }

            // 4) STICKY FULL-WIDTH BOTTOM PROMPT COMPOSER
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .background(
                        Brush.verticalGradient(
                            colors = if (viewMode == StudioViewMode.CODE) {
                                listOf(Color.Transparent, DiyaObsidian.copy(alpha = 0.94f), DiyaObsidian)
                            } else {
                                listOf(Color.Transparent, DiyaBackground.copy(alpha = 0.92f), DiyaBackground)
                            },
                        ),
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Inline build error card with Retry (visible right inside full-screen studio)
                AnimatedVisibility(visible = !buildError.isNullOrBlank() && !isGenerating) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DiyaErrorTint,
                        border = BorderStroke(1.dp, DiyaError.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_studio_error_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = buildError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaError,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (lastSubmittedPrompt.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = DiyaError,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clickable { submitPrompt(lastSubmittedPrompt) }
                                        .testTag("web_studio_retry_btn"),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    ) {
                                        Text(
                                            text = "Retry",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { viewModel.clearWebBuildError() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss build error", tint = DiyaError, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Compact context strip: clear New Site vs Edit Current toggle
                if (isEditableProject && !isGenerating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (!forceNewSite) DiyaGoldTint else DiyaSurface.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, if (!forceNewSite) DiyaGold else DiyaBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { forceNewSite = false }
                                .testTag("web_studio_mode_edit"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = if (!forceNewSite) DiyaGoldDeep else DiyaTextSecondary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Edit Current",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (!forceNewSite) DiyaGoldDeep else DiyaTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (forceNewSite) DiyaGoldTint else DiyaSurface.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, if (forceNewSite) DiyaGold else DiyaBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { forceNewSite = true }
                                .testTag("web_studio_mode_new"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = if (forceNewSite) DiyaGoldDeep else DiyaTextSecondary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "New Site",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (forceNewSite) DiyaGoldDeep else DiyaTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                if (!effectiveIsEdit && !isGenerating) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WebStack.entries.forEach { stack ->
                            val selected = selectedStack == stack
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) DiyaGoldTint else DiyaSurface.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, if (selected) DiyaGold else DiyaBorder),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { selectedStack = stack },
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                ) {
                                    Text(
                                        text = stack.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) DiyaGoldDeep else DiyaTextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Direct Prompt Pill Bar
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (viewMode == StudioViewMode.CODE) Color(0xFF1A1E28) else DiyaSurface,
                    shadowElevation = 10.dp,
                    border = BorderStroke(
                        1.dp,
                        if (viewMode == StudioViewMode.CODE) DiyaGoldBright.copy(alpha = 0.35f) else DiyaGoldBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            placeholder = {
                                Text(
                                    text = if (effectiveIsEdit) {
                                        "Describe what to edit…"
                                    } else {
                                        "Describe NEW website or app to build…"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (viewMode == StudioViewMode.CODE) Color(0xFF9EA6B8) else DiyaTextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = if (viewMode == StudioViewMode.CODE) Color(0xFFF6F2E9) else DiyaTextPrimary,
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                cursorColor = DiyaGold,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitPrompt() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("web_studio_prompt_input"),
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (!isGenerating && promptInput.isNotBlank()) DiyaGold else DiyaGoldTint,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(enabled = !isGenerating && promptInput.isNotBlank()) { submitPrompt() }
                                .testTag("web_studio_generate_btn"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (effectiveIsEdit) Icons.Rounded.AutoAwesome else Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (effectiveIsEdit) "Apply Edit" else "Build New Website",
                                    tint = if (!isGenerating && promptInput.isNotBlank()) Color.White else DiyaGoldDeep,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSavedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSavedSheet = false },
            sheetState = sheetState,
            containerColor = DiyaSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saved Projects (${webProjects.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = DiyaTextPrimary,
                    )
                    IconButton(onClick = { showSavedSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DiyaTextSecondary)
                    }
                }

                if (webProjects.isEmpty()) {
                    Text(
                        text = "No saved websites or apps yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DiyaTextSecondary,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(340.dp),
                    ) {
                        items(webProjects, key = { it.id }) { item ->
                            val isActive = activeProject?.id == item.id
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isActive) DiyaGoldTint else DiyaBackground,
                                border = BorderStroke(1.dp, if (isActive) DiyaGold else DiyaBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectWebProject(item)
                                        selectedStack = WebStack.safeFrom(item.stack)
                                        viewMode = StudioViewMode.PREVIEW
                                        showSavedSheet = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Web,
                                        contentDescription = null,
                                        tint = if (isActive) DiyaGoldDeep else DiyaTextSecondary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = DiyaTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${WebStack.safeFrom(item.stack).label} • ${item.files.size} file(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) DiyaGoldDeep else DiyaTextSecondary,
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteWebProject(item.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = DiyaError, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    darkSurface: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = if (darkSurface) Color(0xCC1E222E) else Color(0xE8FFFFFF),
        border = BorderStroke(1.dp, if (darkSurface) Color(0x44E6BA52) else DiyaGoldBorder),
        shadowElevation = 6.dp,
        modifier = modifier
            .size(48.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (darkSurface) Color(0xFFF3EFE6) else DiyaTextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FloatingModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (active) DiyaGoldTint else Color(0xE8FFFFFF),
        border = BorderStroke(1.dp, if (active) DiyaGold else DiyaBorder),
        shadowElevation = 8.dp,
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) DiyaGoldDeep else DiyaTextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                color = if (active) DiyaGoldDeep else DiyaTextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EmptyFullScreenCanvas(
    title: String,
    subtitle: String,
    onPickStarter: (String, WebStack) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiyaBackground)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = DiyaGoldTint,
                border = BorderStroke(1.dp, DiyaGoldBorder),
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = DiyaGoldDeep, modifier = Modifier.size(28.dp))
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = DiyaTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = DiyaTextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "Modern Cafe Website" to (WebStack.HTML to "Build a stylish modern cafe website with menu filters, gallery, booking form and warm luxury styling"),
                    "SaaS Landing Page" to (WebStack.HTML to "Build a sleek SaaS startup landing page with pricing toggle, features, testimonials and demo modal"),
                    "Task Tracker App" to (WebStack.REACT to "Build a crisp React task & habit tracker app with add/complete/delete, filters and progress bar"),
                ).forEach { (chipLabel, pair) ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = DiyaSurface,
                        border = BorderStroke(1.dp, DiyaGoldBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onPickStarter(pair.second, pair.first) },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Text(chipLabel, style = MaterialTheme.typography.labelMedium, color = DiyaTextPrimary)
                        }
                    }
                }
            }
        }
    }
}

private fun writeBytesToDownloads(
    context: Context,
    fileName: String,
    mimeType: String,
    subFolder: String,
    bytes: ByteArray,
): String? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subFolder")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
        }
        "Downloads/$subFolder/$fileName"
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), subFolder).apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        file.name
    }
}.getOrNull()

private fun saveWebProjectToDownloads(context: Context, project: WebProject) {
    val safeName = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "diya_web" }
    val (fileName, mimeType, bytes) = if (project.files.size > 1) {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            project.files.forEach { wf ->
                zos.putNextEntry(ZipEntry(wf.path.trimStart('/')))
                zos.write(wf.content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            if (project.files.none { it.path.equals("preview.html", true) }) {
                zos.putNextEntry(ZipEntry("preview.html"))
                zos.write(project.previewHtml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        Triple("${safeName}_project.zip", "application/zip", baos.toByteArray())
    } else {
        Triple("$safeName.html", "text/html", project.previewHtml.toByteArray(Charsets.UTF_8))
    }
    val saved = writeBytesToDownloads(context, fileName, mimeType, "Diya Downloads", bytes)
    val msg = if (saved != null) "Saved to $saved" else "Download failed — please try Share."
    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
}

private fun handleWebViewDownload(
    context: Context,
    url: String,
    contentDisposition: String?,
    mimeType: String?,
) {
    runCatching {
        when {
            url.startsWith("data:", ignoreCase = true) -> {
                val commaIdx = url.indexOf(',')
                if (commaIdx <= 5) return@runCatching
                val meta = url.substring(5, commaIdx)
                val dataPart = url.substring(commaIdx + 1)
                val detectedMime = meta.substringBefore(';').ifBlank { mimeType ?: "application/octet-stream" }
                val bytes = if (meta.contains(";base64", ignoreCase = true)) {
                    Base64.decode(dataPart, Base64.DEFAULT)
                } else {
                    Uri.decode(dataPart).toByteArray(Charsets.UTF_8)
                }
                val ext = when {
                    "html" in detectedMime -> "html"
                    "json" in detectedMime -> "json"
                    "csv" in detectedMime -> "csv"
                    "png" in detectedMime -> "png"
                    "jpeg" in detectedMime || "jpg" in detectedMime -> "jpg"
                    "svg" in detectedMime -> "svg"
                    "pdf" in detectedMime -> "pdf"
                    else -> "txt"
                }
                val fileName = URLUtil.guessFileName(null, contentDisposition, detectedMime)
                    .takeIf { it.isNotBlank() && it != "downloadfile.bin" }
                    ?: "diya_web_${System.currentTimeMillis()}.$ext"
                val saved = writeBytesToDownloads(context, fileName, detectedMime, "Diya Web Downloads", bytes)
                Toast.makeText(
                    context,
                    if (saved != null) "Downloaded: $saved" else "Could not save download",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true) -> {
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                val req = android.app.DownloadManager.Request(Uri.parse(url))
                    .setTitle(fileName)
                    .setMimeType(mimeType)
                    .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Diya Web Downloads/$fileName")
                } else {
                    req.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "Diya Web Downloads/$fileName")
                }
                dm.enqueue(req)
                Toast.makeText(context, "Downloading $fileName...", Toast.LENGTH_SHORT).show()
            }
            else -> {
                Toast.makeText(context, "Use the top Download button to save this project.", Toast.LENGTH_SHORT).show()
            }
        }
    }.onFailure {
        Toast.makeText(context, "Download error: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

private fun shareWebProjectHtml(context: Context, project: WebProject) {
    runCatching {
        val dir = File(context.filesDir, "web_exports").apply { mkdirs() }
        val safeName = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "diya_web" }
        val file = File(dir, "$safeName.html")
        file.writeText(project.previewHtml)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_SUBJECT, project.title)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${project.title} HTML"))
    }.onFailure {
        Toast.makeText(context, "Share error: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun WebBuildMatrixOverlay(progress: WebBuildProgress) {
    // Infinite transition runs ONLY while actively building (zero idle CPU/GPU cost)
    val infinite = rememberInfiniteTransition(label = "webBuildOrb")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "spinDeg",
    )
    val animatedPct by animateIntAsState(
        targetValue = progress.percent.coerceIn(0, 100),
        animationSpec = tween(280),
        label = "pctInt",
    )
    val animatedSweep by animateFloatAsState(
        targetValue = (progress.percent.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = tween(280),
        label = "pctSweep",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiyaBackground)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 7.dp.toPx()
                    val radius = (size.minDimension / 2f) - strokeWidth
                    drawCircle(
                        color = DiyaBorder,
                        radius = radius,
                        style = Stroke(width = strokeWidth),
                    )
                    rotate(spinDeg) {
                        drawArc(
                            color = DiyaGold.copy(alpha = 0.28f),
                            startAngle = 0f,
                            sweepAngle = 84f,
                            useCenter = false,
                            topLeft = Offset(strokeWidth * 2f, strokeWidth * 2f),
                            size = Size(size.width - strokeWidth * 4f, size.height - strokeWidth * 4f),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    drawArc(
                        color = if (progress.isComplete) DiyaSuccess else DiyaGold,
                        startAngle = -90f,
                        sweepAngle = animatedSweep.coerceAtLeast(16f),
                        useCenter = false,
                        topLeft = Offset(strokeWidth, strokeWidth),
                        size = Size(size.width - strokeWidth * 2f, size.height - strokeWidth * 2f),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$animatedPct%",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = DiyaTextPrimary,
                    )
                    Text(
                        text = if (progress.isComplete) "READY" else "BUILDING",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (progress.isComplete) DiyaSuccess else DiyaGoldDeep,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = progress.stageTitle.ifBlank { "Crafting your site…" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = DiyaTextPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = progress.detail.ifBlank { "Preparing clean responsive code…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = DiyaTextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
