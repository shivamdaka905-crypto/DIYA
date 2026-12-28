package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.DetectedVideoLink
import com.example.data.DownloadedMediaItem
import com.example.data.MediaPlatform
import com.example.data.VideoAnalysisResult
import com.example.data.VideoDownloadProgress
import com.example.data.VideoQualityOption
import com.example.media.DiyaVideoDownloader
import com.example.ui.DiyaViewModel
import com.example.ui.components.DiyaIconBadge
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaSectionLabel
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaDividerColor
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaErrorTint
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaOnGold
import com.example.ui.theme.DiyaShadowWarm
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSuccessTint
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import com.example.ui.theme.JetBrainsMonoFont

@Composable
fun VideoDownloaderScreen(
    viewModel: DiyaViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val inputUrl by viewModel.downloaderUrlInput.collectAsState()
    val isAnalyzing by viewModel.isAnalyzingVideo.collectAsState()
    val analysisResult by viewModel.videoAnalysisResult.collectAsState()
    val analysisError by viewModel.videoAnalysisError.collectAsState()
    val selectedQuality by viewModel.selectedVideoQuality.collectAsState()
    val downloadProgress by viewModel.videoDownloadProgress.collectAsState()
    val downloadedItems by viewModel.downloadedMedia.collectAsState()
    val detectedLink by viewModel.detectedVideoLink.collectAsState()

    val typedPlatform = remember(inputUrl) {
        val extracted = DiyaVideoDownloader.extractBestVideoUrl(inputUrl)
        extracted?.let { DiyaVideoDownloader.classifyPlatform(it) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = onDismiss)

        DiyaLuxuryBackdrop(imageAlpha = 0.65f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header
                Surface(
                    color = DiyaSurface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            DiyaIconBadge(icon = Icons.Rounded.DownloadForOffline, active = true)
                            Column {
                                Text(
                                    text = "Video Downloader",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DiyaTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "YT • IG • FB • TikTok • X • Any Link",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaGoldDeep,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("video_downloader_close_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Video Downloader",
                                tint = DiyaTextPrimary,
                            )
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DiyaTokens.ScreenPadding, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Supported Platforms Banner
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.CardRadius),
                        color = DiyaSurface.copy(alpha = 0.96f),
                        shadowElevation = 3.dp,
                        border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    MediaPlatform.YOUTUBE,
                                    MediaPlatform.INSTAGRAM,
                                    MediaPlatform.FACEBOOK,
                                    MediaPlatform.TIKTOK,
                                    MediaPlatform.X_TWITTER,
                                    MediaPlatform.REDDIT,
                                    MediaPlatform.VIMEO,
                                    MediaPlatform.THREADS,
                                    MediaPlatform.PINTEREST,
                                ).forEach { plat ->
                                    val isMatched = typedPlatform == plat
                                    Surface(
                                        shape = RoundedCornerShape(DiyaTokens.PillRadius),
                                        color = if (isMatched) DiyaGoldTint else DiyaSurfaceRaised,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isMatched) DiyaGold else DiyaBorder,
                                        ),
                                    ) {
                                        Text(
                                            text = plat.displayName,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isMatched) DiyaGoldDeep else DiyaTextSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = inputUrl,
                                onValueChange = { viewModel.updateDownloaderUrlInput(it) },
                                label = { Text("Paste video link (YT, IG, FB, X, TikTok, URL)") },
                                placeholder = { Text("https://youtube.com/... or https://instagram.com/reel/...") },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = if (typedPlatform != null) DiyaGoldDeep else DiyaTextTertiary,
                                    )
                                },
                                trailingIcon = {
                                    if (inputUrl.isNotBlank()) {
                                        IconButton(
                                            onClick = { viewModel.updateDownloaderUrlInput("") },
                                            modifier = Modifier.testTag("video_url_clear_btn"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear link",
                                                tint = DiyaTextSecondary,
                                            )
                                        }
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = DiyaTextPrimary),
                                shape = RoundedCornerShape(DiyaTokens.InputRadius),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = DiyaSurface,
                                    unfocusedContainerColor = DiyaSurfaceRaised,
                                    focusedBorderColor = DiyaGold,
                                    unfocusedBorderColor = DiyaBorder,
                                    cursorColor = DiyaGold,
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        focusManager.clearFocus()
                                        viewModel.analyzeVideoLink(inputUrl)
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_url_input"),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clipText = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        val extracted = DiyaVideoDownloader.extractBestVideoUrl(clipText)
                                        if (!extracted.isNullOrBlank()) {
                                            viewModel.updateDownloaderUrlInput(extracted)
                                            viewModel.analyzeVideoLink(extracted)
                                        } else {
                                            Toast.makeText(context, "No video link found in clipboard", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                                    border = BorderStroke(1.dp, DiyaGoldBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("video_paste_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = null,
                                        tint = DiyaGoldDeep,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Paste & Go",
                                        color = DiyaGoldDeep,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Button(
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.analyzeVideoLink(inputUrl)
                                    },
                                    enabled = inputUrl.isNotBlank() && !isAnalyzing,
                                    shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DiyaGold,
                                        contentColor = DiyaOnGold,
                                        disabledContainerColor = DiyaBorder,
                                        disabledContentColor = DiyaTextTertiary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("video_analyze_button"),
                                ) {
                                    if (isAnalyzing) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = DiyaOnGold,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Fetching...",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.HighQuality,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Get Video",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Detected link suggestion inside Downloader (if different from current input)
                    val extraDetected = detectedLink?.takeIf { it.url != inputUrl.trim() }
                    AnimatedVisibility(visible = extraDetected != null) {
                        extraDetected?.let { det ->
                            Surface(
                                shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                                color = DiyaGoldTint,
                                border = BorderStroke(1.dp, DiyaGoldBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.updateDownloaderUrlInput(det.url)
                                        viewModel.analyzeVideoLink(det.url)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = DiyaGoldDeep)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Detected ${det.platform.displayName} link (${det.sourceLabel})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = DiyaGoldDeep,
                                        )
                                        Text(
                                            text = det.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DiyaTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "LOAD",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = DiyaGoldDeep,
                                    )
                                }
                            }
                        }
                    }

                    // Active Download Progress Card
                    AnimatedVisibility(visible = downloadProgress.active) {
                        ActiveDownloadProgressCard(
                            progress = downloadProgress,
                            onCancel = { viewModel.cancelActiveVideoDownload() },
                        )
                    }

                    // Error Message Card with Smart Browser Fallback
                    AnimatedVisibility(visible = !analysisError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(DiyaTokens.CardRadius),
                            color = DiyaErrorTint,
                            border = BorderStroke(1.dp, DiyaError.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = analysisError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DiyaError,
                                )
                                if (inputUrl.isNotBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DiyaSecondaryButton(
                                            text = "Retry",
                                            onClick = { viewModel.analyzeVideoLink(inputUrl) },
                                        )
                                        DiyaSecondaryButton(
                                            text = "Open in Browser",
                                            onClick = {
                                                val norm = DiyaVideoDownloader.normalizeUrl(inputUrl)
                                                onDismiss()
                                                viewModel.openBrowser(norm)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Analyzed Video Preview + Resolution Picker
                    analysisResult?.let { analysis ->
                        AnalyzedVideoQualityCard(
                            analysis = analysis,
                            selectedQuality = selectedQuality ?: analysis.options.firstOrNull(),
                            isDownloading = downloadProgress.active,
                            onSelectQuality = { viewModel.selectVideoQuality(it) },
                            onStartDownload = { chosen ->
                                viewModel.startVideoDownload(analysis, chosen)
                            },
                        )
                    }

                    // Recent Saved Downloads Library
                    DiyaSectionLabel("RECENT DOWNLOADS (${downloadedItems.size})")
                    if (downloadedItems.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(DiyaTokens.CardRadius),
                            color = DiyaSurface.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, DiyaBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = DiyaGoldDeep,
                                    modifier = Modifier.size(28.dp),
                                )
                                Column {
                                    Text(
                                        text = "No videos saved yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DiyaTextPrimary,
                                    )
                                    Text(
                                        text = "Downloaded videos save straight to Movies/Diya Downloads in highest resolution.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DiyaTextSecondary,
                                    )
                                }
                            }
                        }
                    } else {
                        downloadedItems.forEach { item ->
                            DownloadedMediaRowCard(
                                item = item,
                                onOpen = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(item.contentUriString), item.mimeType)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Play ${item.title}"))
                                    }.onFailure {
                                        Toast.makeText(context, "Could not open file from Gallery", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onShare = {
                                    runCatching {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = item.mimeType
                                            putExtra(Intent.EXTRA_STREAM, Uri.parse(item.contentUriString))
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share ${item.title}"))
                                    }
                                },
                                onDelete = { viewModel.deleteDownloadedMediaRecord(item.id) },
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadProgressCard(
    progress: VideoDownloadProgress,
    onCancel: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.CardRadius),
        color = DiyaObsidian,
        border = BorderStroke(1.5.dp, DiyaGoldBright),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_download_progress_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = DiyaGoldBright)
                    Column {
                        Text(
                            text = progress.title.ifBlank { "Downloading Video" },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${progress.platform.displayName} • ${progress.qualityLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DiyaGoldBright,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = "${(progress.progressFraction * 100).toInt().coerceIn(0, 100)}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFont),
                    color = DiyaGoldBright,
                )
            }

            LinearProgressIndicator(
                progress = { progress.progressFraction.coerceIn(0f, 1f) },
                color = DiyaGoldBright,
                trackColor = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = progress.stageText.ifBlank { "Downloading..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("video_cancel_download_btn"),
                ) {
                    Text("Cancel", color = DiyaGoldBright, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AnalyzedVideoQualityCard(
    analysis: VideoAnalysisResult,
    selectedQuality: VideoQualityOption?,
    isDownloading: Boolean,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onStartDownload: (VideoQualityOption) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.CardRadius),
        color = DiyaSurface.copy(alpha = 0.98f),
        shadowElevation = 5.dp,
        border = BorderStroke(1.dp, DiyaGoldBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_analysis_result_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Video Metadata Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiyaObsidian),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!analysis.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = analysis.thumbnailUrl,
                            contentDescription = analysis.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = DiyaGoldBright,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = DiyaObsidian.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp),
                    ) {
                        Text(
                            text = analysis.platform.badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = DiyaGoldBright,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = analysis.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = DiyaTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subMeta = buildList {
                        add(analysis.platform.displayName)
                        if (analysis.author.isNotBlank()) add(analysis.author)
                        if (analysis.durationSec > 0L) {
                            val m = analysis.durationSec / 60
                            val s = analysis.durationSec % 60
                            add("%d:%02d".format(m, s))
                        }
                    }.joinToString(" • ")
                    Text(
                        text = subMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = DiyaDividerColor)

            Text(
                text = "CHOOSE RESOLUTION (${analysis.options.size} AVAILABLE)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = DiyaGoldDeep,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                analysis.options.forEach { option ->
                    val selected = selectedQuality?.id == option.id
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                        color = if (selected) DiyaGoldTint else DiyaSurfaceRaised,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) DiyaGold else DiyaBorder,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DiyaTokens.ButtonRadius))
                            .clickable { onSelectQuality(option) }
                            .testTag("quality_option_${option.shortTag.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (option.isHighestRecommended) DiyaObsidian else DiyaSurface,
                                border = BorderStroke(1.dp, if (option.isHighestRecommended) DiyaGoldBright else DiyaBorder),
                            ) {
                                Text(
                                    text = option.shortTag,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFont,
                                    ),
                                    color = if (option.isHighestRecommended) DiyaGoldBright else DiyaTextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = DiyaTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (option.isHighestRecommended) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = DiyaGold,
                                        ) {
                                            Text(
                                                text = "MAX",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = DiyaOnGold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                                val detailText = buildList {
                                    if (option.isAudioOnly) {
                                        add("Audio Track")
                                    } else if (option.audioMuxUrl != null) {
                                        add("HD + Audio")
                                    } else if (option.hasAudioTrack) {
                                        add("Video + Audio")
                                    }
                                    if (option.estimatedBytes > 0L) {
                                        add(DiyaVideoDownloader.formatBytes(option.estimatedBytes))
                                    }
                                }.joinToString(" • ")
                                if (detailText.isNotBlank()) {
                                    Text(
                                        text = detailText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DiyaTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Icon(
                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (selected) "Selected resolution" else "Select resolution",
                                tint = if (selected) DiyaGoldDeep else DiyaTextTertiary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            selectedQuality?.let { chosen ->
                Button(
                    onClick = { onStartDownload(chosen) },
                    enabled = !isDownloading,
                    shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DiyaObsidian,
                        contentColor = DiyaGoldBright,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("video_start_download_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = DiyaGoldBright,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (chosen.isHighestRecommended) {
                            "Download Highest Quality (${chosen.shortTag})"
                        } else {
                            "Download ${chosen.shortTag} Now"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = DiyaGoldBright,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedMediaRowCard(
    item: DownloadedMediaItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val platform = remember(item.platform) { MediaPlatform.safeFrom(item.platform) }
    Surface(
        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
        color = DiyaSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, DiyaBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DiyaTokens.ButtonRadius))
            .clickable { onOpen() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = DiyaSuccessTint,
                border = BorderStroke(1.dp, DiyaSuccess.copy(alpha = 0.35f)),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.mimeType.startsWith("audio/")) Icons.Rounded.GraphicEq else Icons.Rounded.DownloadDone,
                        contentDescription = null,
                        tint = DiyaSuccess,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = DiyaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${platform.displayName} • ${item.qualityLabel} • ${DiyaVideoDownloader.formatBytes(item.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = DiyaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onOpen) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play video", tint = DiyaGoldDeep)
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = "Share video", tint = DiyaTextSecondary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from list", tint = DiyaTextTertiary)
            }
        }
    }
}

/**
 * Floating luxury banner displayed automatically when Diya detects a video link in Clipboard or text input.
 */
@Composable
fun DetectedVideoLinkBanner(
    detectedLink: DetectedVideoLink?,
    onDownloadClick: (DetectedVideoLink) -> Unit,
    onDismissClick: (DetectedVideoLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = detectedLink != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        detectedLink?.let { link ->
            Surface(
                shape = RoundedCornerShape(DiyaTokens.CardRadius),
                color = DiyaObsidian.copy(alpha = 0.96f),
                shadowElevation = 8.dp,
                border = BorderStroke(1.2.dp, DiyaGoldBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(DiyaTokens.CardRadius),
                        ambientColor = DiyaShadowWarm,
                        spotColor = DiyaShadowWarm,
                    )
                    .testTag("detected_video_link_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = DiyaGold,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = null,
                                tint = DiyaOnGold,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${link.platform.displayName} Link Detected",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = DiyaGoldBright,
                                maxLines = 1,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    text = link.sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            text = link.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Button(
                        onClick = { onDownloadClick(link) },
                        shape = RoundedCornerShape(DiyaTokens.PillRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DiyaGoldBright,
                            contentColor = DiyaOnGold,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("detected_link_download_btn"),
                    ) {
                        Text(
                            text = "Download",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }

                    IconButton(
                        onClick = { onDismissClick(link) },
                        modifier = Modifier.testTag("detected_link_dismiss_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss detected video link",
                            tint = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}
