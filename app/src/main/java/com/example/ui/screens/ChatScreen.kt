package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ChatMessage
import com.example.ui.DiyaViewModel
import com.example.ui.components.DiyaEmptyState
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPearlAvatar
import com.example.ui.components.DiyaScreenTitleBlock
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
import com.example.ui.theme.DiyaOnGold
import com.example.ui.theme.DiyaOnObsidian
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import java.io.File

@Composable
fun ChatScreen(viewModel: DiyaViewModel) {
    val config by viewModel.config.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val isSending by viewModel.isSending.collectAsState()
    val isAgentRunning by viewModel.isAgentRunning.collectAsState()
    val streamingPreview by viewModel.streamingPreview.collectAsState()
    val error by viewModel.assistantError.collectAsState()

    var input by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }
    var attachedImageUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachedImageUri = uri
    }

    LaunchedEffect(messages.size, streamingPreview) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    DiyaLuxuryBackdrop(imageAlpha = 0.55f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = DiyaTokens.ScreenPadding, vertical = 14.dp),
        ) {
            // Luxury Header Bubble
            Surface(
                shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
                color = DiyaSurface.copy(alpha = 0.94f),
                shadowElevation = 3.dp,
                border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DiyaPearlAvatar(size = 42.dp)
                    DiyaScreenTitleBlock(
                        title = "${config.assistantName} Chat",
                        subtitle = "Web Search • Calls • Screen Agent",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { speakReplies = !speakReplies }) {
                                    Icon(
                                        imageVector = if (speakReplies) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                        contentDescription = "Toggle spoken replies",
                                        tint = if (speakReplies) DiyaGoldDeep else DiyaTextTertiary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                IconButton(onClick = { viewModel.clearChat() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Clear chat",
                                        tint = DiyaTextSecondary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

        Spacer(Modifier.height(12.dp))

        if (error != null) {
            Surface(
                shape = RoundedCornerShape(DiyaTokens.ChipRadius),
                color = DiyaErrorTint,
                border = BorderStroke(1.dp, DiyaError.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = DiyaError,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = error!!,
                        color = DiyaError,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.clearBanner() }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = DiyaError,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
        ) {
            if (messages.isEmpty() && !isSending) {
                item {
                    DiyaEmptyState(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "${config.assistantName} se kuch bhi poochho",
                        subtitle = "Try: \"Rahul ko WhatsApp pe voice note bhej do ki main 10 min me aa raha hoon\"",
                    )
                }
            }

            items(messages, key = { it.id.ifBlank { it.text.hashCode().toString() } }) { msg ->
                ChatBubble(
                    msg = msg,
                    onOpenUrl = { url -> viewModel.openBrowser(url) },
                )
            }

            if (isSending || isAgentRunning) {
                item {
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.CardRadius),
                        color = DiyaSurface,
                        border = BorderStroke(1.dp, DiyaBorder),
                        modifier = Modifier.fillMaxWidth(0.88f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = DiyaGold,
                                trackColor = DiyaSurfaceRaised,
                            )
                            Text(
                                text = streamingPreview.ifBlank {
                                    if (isAgentRunning) "Screen par kaam chal raha hai..." else "${config.assistantName}..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = DiyaTextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            if (isAgentRunning) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DiyaErrorTint,
                                    border = BorderStroke(1.dp, DiyaError.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { viewModel.stopAutonomousTask() }
                                        .testTag("chat_stop_agent_btn"),
                                ) {
                                    Text(
                                        text = "Stop",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = DiyaError,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Attached photo preview
        if (attachedImageUri != null) {
            Surface(
                shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                color = DiyaSurface,
                border = BorderStroke(1.dp, DiyaBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AsyncImage(
                        model = attachedImageUri,
                        contentDescription = "Attached photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Text(
                        text = "Photo attached — ab sawaal likho",
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { attachedImageUri = null }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove photo",
                            tint = DiyaTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Composer
        val canSend = input.isNotBlank() || attachedImageUri != null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(DiyaTokens.InputRadius),
                color = DiyaSurface,
                border = BorderStroke(1.dp, DiyaBorder),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(DiyaTokens.InputRadius))
                    .clickable {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Attach photo",
                        tint = DiyaTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = {
                    Text(
                        text = "${config.assistantName} se kuch bhi poochho…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DiyaTextTertiary,
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = DiyaTextPrimary),
                shape = RoundedCornerShape(DiyaTokens.InputRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = DiyaSurface,
                    unfocusedContainerColor = DiyaSurface,
                    focusedBorderColor = DiyaGold,
                    unfocusedBorderColor = DiyaBorder,
                    focusedTextColor = DiyaTextPrimary,
                    unfocusedTextColor = DiyaTextPrimary,
                    cursorColor = DiyaGold,
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val t = input
                            val img = attachedImageUri
                            input = ""
                            attachedImageUri = null
                            viewModel.sendQuery(t, attachedImageUri = img, speakReply = speakReplies)
                        },
                        enabled = canSend,
                        modifier = Modifier.testTag("chat_send_button"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (canSend) DiyaGold else DiyaSurfaceRaised),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (canSend) DiyaOnGold else DiyaTextTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (canSend) {
                            val t = input
                            val img = attachedImageUri
                            input = ""
                            attachedImageUri = null
                            viewModel.sendQuery(t, attachedImageUri = img, speakReply = speakReplies)
                        }
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input"),
            )
        }
    }
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    onOpenUrl: (String) -> Unit,
) {
    val isUser = msg.role == "USER"
    val isWebSearch = !isUser && com.example.data.WebSearchMeta.isWebSearchSummary(msg.actionSummary)
    val webSources = remember(msg.actionSummary) {
        if (isWebSearch) com.example.data.WebSearchMeta.decode(msg.actionSummary) else emptyList()
    }
    val bubbleShape = RoundedCornerShape(
        topStart = DiyaTokens.BubbleRadius,
        topEnd = DiyaTokens.BubbleRadius,
        bottomStart = if (isUser) DiyaTokens.BubbleRadius else 6.dp,
        bottomEnd = if (isUser) 6.dp else DiyaTokens.BubbleRadius,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!isUser) {
            DiyaPearlAvatar(size = 28.dp, modifier = Modifier.padding(end = 8.dp, bottom = 2.dp))
        }
        Surface(
            shape = bubbleShape,
            color = if (isUser) DiyaObsidian else DiyaSurface.copy(alpha = 0.96f),
            shadowElevation = if (isUser) 4.dp else 2.dp,
            border = BorderStroke(1.dp, if (isUser) DiyaGoldBright.copy(alpha = 0.65f) else DiyaBorder),
            modifier = Modifier.widthIn(max = 308.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!msg.imagePath.isNullOrBlank()) {
                    val imgFile = remember(msg.imagePath) { File(msg.imagePath) }
                    if (imgFile.exists()) {
                        AsyncImage(
                            model = imgFile,
                            contentDescription = "Generated image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                }
                if (isWebSearch) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DiyaGoldTint,
                        border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = if (webSources.isNotEmpty()) {
                                "🌐 Searched the web • ${webSources.size} sources"
                            } else {
                                "🌐 Searched the web"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = DiyaGoldDeep,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) DiyaOnObsidian else DiyaTextPrimary,
                )
                if (isWebSearch && webSources.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        webSources.forEach { src ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DiyaSurfaceRaised,
                                border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onOpenUrl(src.url) }
                                    .testTag("chat_search_source_chip"),
                            ) {
                                Text(
                                    text = "↗ ${src.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DiyaGoldDeep,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                } else if (!isUser && !msg.actionSummary.isNullOrBlank() && !isWebSearch) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DiyaGoldTint,
                        border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = msg.actionSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = DiyaGoldDeep,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
