package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import com.example.update.AppUpdateInfo
import com.example.update.DiyaAppUpdater
import com.example.update.UpdateStatus

@Composable
fun DiyaUpdateBanner(
    status: UpdateStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = status is UpdateStatus.Available ||
        status is UpdateStatus.Downloading ||
        status is UpdateStatus.ReadyToInstall ||
        status is UpdateStatus.NeedsInstallPermission

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val (title, subtitle, actionLabel) = when (status) {
            is UpdateStatus.Available -> Triple(
                "Naya Update Ready • v${status.info.versionName}",
                status.info.changelog.lineSequence().firstOrNull()?.take(60)
                    ?: "Tap karke direct download aur install karo",
                "Update",
            )
            is UpdateStatus.Downloading -> {
                val pctLabel = if (status.progress >= 0f) "${(status.progress * 100).toInt()}%" else "Downloading…"
                Triple(
                    "Updating v${status.info.versionName} • $pctLabel",
                    "${DiyaAppUpdater.formatBytes(status.downloadedBytes)} / ${DiyaAppUpdater.formatBytes(status.totalBytes)}",
                    "Open",
                )
            }
            is UpdateStatus.ReadyToInstall -> Triple(
                "Update Ready • v${status.info.versionName}",
                "Download complete — install karne ke liye tap karo",
                "Install",
            )
            is UpdateStatus.NeedsInstallPermission -> Triple(
                "Permission Chahiye • v${status.info.versionName}",
                "Install allow karne ke liye yahan tap karo",
                "Allow",
            )
            else -> Triple("", "", "")
        }

        Surface(
            shape = RoundedCornerShape(DiyaTokens.ChipRadius),
            color = DiyaObsidian.copy(alpha = 0.95f),
            border = BorderStroke(1.dp, DiyaGoldBright),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DiyaTokens.ChipRadius))
                .clickable(onClick = onClick)
                .testTag("home_update_banner"),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = "Update available",
                        tint = DiyaGoldBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = DiyaGoldBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = DiyaSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.PillRadius),
                        color = DiyaGoldBright,
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = DiyaObsidian,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                if (status is UpdateStatus.Downloading) {
                    Spacer(Modifier.height(8.dp))
                    if (status.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { status.progress },
                            color = DiyaGoldBright,
                            trackColor = DiyaSurface.copy(alpha = 0.22f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    } else {
                        LinearProgressIndicator(
                            color = DiyaGoldBright,
                            trackColor = DiyaSurface.copy(alpha = 0.22f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DiyaAppUpdateDialog(
    status: UpdateStatus,
    onStartDownload: (AppUpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onCheckAgain: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            if (status !is UpdateStatus.Downloading) onDismiss()
        },
        containerColor = DiyaSurface,
        icon = {
            Icon(
                imageVector = when (status) {
                    is UpdateStatus.UpToDate -> Icons.Rounded.CheckCircle
                    is UpdateStatus.Error -> Icons.Rounded.ErrorOutline
                    is UpdateStatus.NeedsInstallPermission -> Icons.Rounded.Security
                    else -> Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = when (status) {
                    is UpdateStatus.UpToDate -> DiyaSuccess
                    is UpdateStatus.Error -> DiyaError
                    else -> DiyaGoldDeep
                },
                modifier = Modifier.size(30.dp),
            )
        },
        title = {
            Text(
                text = when (status) {
                    is UpdateStatus.Checking -> "Update Check Ho Raha Hai…"
                    is UpdateStatus.Available -> "Naya Update v${status.info.versionName}"
                    is UpdateStatus.Downloading -> "Download Ho Raha Hai…"
                    is UpdateStatus.ReadyToInstall -> "Update Install Ready!"
                    is UpdateStatus.NeedsInstallPermission -> "Install Permission Allow Karo"
                    is UpdateStatus.UpToDate -> "App Updated Hai!"
                    is UpdateStatus.Error -> "Update Error"
                    UpdateStatus.Idle -> "Diya App Update"
                },
                style = MaterialTheme.typography.titleLarge,
                color = DiyaTextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (status) {
                    is UpdateStatus.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = DiyaGoldDeep,
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = "Latest release server se check ki ja rahi hai…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DiyaTextSecondary,
                            )
                        }
                    }

                    is UpdateStatus.Available -> {
                        Text(
                            text = "Current: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})  →  New: v${status.info.versionName} (${status.info.versionCode})",
                            style = MaterialTheme.typography.labelLarge,
                            color = DiyaGoldDeep,
                        )
                        if (status.info.changelog.isNotBlank()) {
                            Text(
                                text = "Kya naya hai:",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = DiyaTextPrimary,
                            )
                            Text(
                                text = status.info.changelog,
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        } else {
                            Text(
                                text = "Update dabate hi naya version khud download ho jayega aur installer open ho jayega (Android me bas ek baar Install/Update confirm karna hoga). Tumhari chats, yaadein aur API key safe rahengi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        }
                    }

                    is UpdateStatus.Downloading -> {
                        val pctText = if (status.progress >= 0f) "${(status.progress * 100).toInt()}%" else ""
                        Text(
                            text = "v${status.info.versionName} download ho raha hai $pctText",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = DiyaTextPrimary,
                        )
                        if (status.progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { status.progress },
                                color = DiyaGold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                        } else {
                            LinearProgressIndicator(
                                color = DiyaGold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                        }
                        Text(
                            text = "${DiyaAppUpdater.formatBytes(status.downloadedBytes)} / ${DiyaAppUpdater.formatBytes(status.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = DiyaTextTertiary,
                        )
                    }

                    is UpdateStatus.ReadyToInstall -> {
                        Text(
                            text = "v${status.info.versionName} download ho chuka hai! Ab 'Install Now' dabao — Android installer khul jayega aur purana data safe rahega.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DiyaTextSecondary,
                        )
                    }

                    is UpdateStatus.NeedsInstallPermission -> {
                        Text(
                            text = "App ke andar se direct update install karne ke liye ek baar 'Install unknown apps' me Diya ko ON kar do. Wapas aate hi installer khud khul jayega!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DiyaTextSecondary,
                        )
                    }

                    is UpdateStatus.UpToDate -> {
                        Text(
                            text = "Abhi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) latest version hai.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DiyaTextSecondary,
                        )
                    }

                    is UpdateStatus.Error -> {
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = DiyaError,
                        )
                    }

                    UpdateStatus.Idle -> {
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DiyaTextSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (status) {
                is UpdateStatus.Available -> {
                    DiyaPrimaryButton(
                        text = "Update Now",
                        icon = Icons.Rounded.Download,
                        onClick = { onStartDownload(status.info) },
                        modifier = Modifier.testTag("update_dialog_download_btn"),
                    )
                }
                is UpdateStatus.ReadyToInstall -> {
                    DiyaPrimaryButton(
                        text = "Install Now",
                        onClick = onInstallNow,
                        modifier = Modifier.testTag("update_dialog_install_btn"),
                    )
                }
                is UpdateStatus.NeedsInstallPermission -> {
                    DiyaPrimaryButton(
                        text = "Allow & Install",
                        onClick = onOpenPermissionSettings,
                        modifier = Modifier.testTag("update_dialog_allow_btn"),
                    )
                }
                is UpdateStatus.Error -> {
                    DiyaPrimaryButton(
                        text = "Retry",
                        onClick = onCheckAgain,
                    )
                }
                is UpdateStatus.Downloading -> {
                    Spacer(Modifier.width(1.dp))
                }
                else -> {
                    DiyaPrimaryButton(
                        text = "Theek hai",
                        onClick = onDismiss,
                    )
                }
            }
        },
        dismissButton = {
            if (status is UpdateStatus.Downloading) {
                TextButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.testTag("update_dialog_cancel_btn"),
                ) {
                    Text("Cancel", color = DiyaError)
                }
            } else if (status is UpdateStatus.Available || status is UpdateStatus.NeedsInstallPermission || status is UpdateStatus.ReadyToInstall || status is UpdateStatus.Error) {
                TextButton(onClick = onDismiss) {
                    Text("Baad me", color = DiyaTextSecondary)
                }
            }
        },
    )
}
