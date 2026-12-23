package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.DiyaViewModel
import com.example.R
import com.example.ui.components.DiyaChip
import com.example.ui.components.DiyaGroupedCard
import com.example.ui.components.DiyaHeroBannerCard
import com.example.ui.components.DiyaIconBadge
import com.example.ui.components.DiyaInsetDivider
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaSectionLabel
import com.example.ui.components.DiyaTextField
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaDividerColor
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTokens

@Composable
fun MarketingHubScreen(
    viewModel: DiyaViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val result by viewModel.marketingCampaign.collectAsState()
    val isGenerating by viewModel.isGeneratingMarketing.collectAsState()
    val config by viewModel.config.collectAsState()

    val campaignTypes = listOf(
        "Social & Reels",
        "Meta / Google Ads",
        "SEO & Web Copy",
        "WhatsApp Promo",
        "Launch Plan",
    )
    var selectedType by remember { mutableStateOf(campaignTypes.first()) }
    var selectedLanguage by remember { mutableStateOf(config.preferredLanguage.ifBlank { "Hinglish" }) }
    var businessInput by remember { mutableStateOf("") }

    fun copyToClip(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied!", Toast.LENGTH_SHORT).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = DiyaBackground,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DiyaSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        DiyaIconBadge(icon = Icons.Rounded.Campaign, active = true)
                        Column {
                            Text(
                                text = "Diya Marketing Lab",
                                style = MaterialTheme.typography.titleMedium,
                                color = DiyaTextPrimary,
                            )
                            Text(
                                text = "Reels • Ads • SEO • WhatsApp • AI Posters",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("marketing_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Marketing Studio", tint = DiyaTextSecondary)
                    }
                }
                HorizontalDivider(color = DiyaDividerColor, thickness = 1.dp)

                if (isGenerating) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = DiyaGold,
                        trackColor = DiyaSurfaceRaised,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(DiyaTokens.ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DiyaHeroBannerCard(
                        imageRes = R.drawable.img_diya_studio_gold_1797741775140,
                        eyebrow = "Growth Studio",
                        title = "Campaign Architect",
                        subtitle = "AI viral hooks, ad copy, WhatsApp broadcasts & SEO",
                    )
                    Column {
                        DiyaSectionLabel("Campaign Type")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            campaignTypes.forEach { t ->
                                DiyaChip(
                                    label = t,
                                    selected = selectedType == t,
                                    onClick = { selectedType = t },
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Hinglish", "Hindi", "English").forEach { lang ->
                            DiyaChip(
                                label = lang,
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang },
                            )
                        }
                    }

                    DiyaTextField(
                        value = businessInput,
                        onValueChange = { businessInput = it },
                        label = "Describe your business, product, or offer",
                        placeholder = "e.g. Organic cold brew coffee brand launch, 20% off first order",
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("marketing_business_input"),
                    )

                    DiyaPrimaryButton(
                        text = "Generate Campaign",
                        icon = Icons.Rounded.AutoAwesome,
                        loading = isGenerating,
                        enabled = !isGenerating && businessInput.isNotBlank(),
                        onClick = {
                            viewModel.generateMarketingCampaign(
                                business = businessInput,
                                type = selectedType,
                                language = selectedLanguage,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("marketing_generate_btn"),
                    )

                    result?.let { camp ->
                        MarketingCard(
                            title = "Viral Hook • ${camp.title}",
                            body = camp.hook,
                            onCopy = { copyToClip("Hook", camp.hook) },
                        )
                        MarketingCard(
                            title = "${camp.campaignType} Copy",
                            body = camp.mainCopy,
                            onCopy = { copyToClip("Ad Copy", camp.mainCopy) },
                        )
                        DiyaGroupedCard {
                            Column(
                                modifier = Modifier.padding(DiyaTokens.CardPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "WhatsApp Broadcast Copy",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DiyaTextPrimary,
                                )
                                Text(
                                    text = camp.whatsappCopy,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DiyaTextSecondary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DiyaSecondaryButton(
                                        text = "Copy",
                                        icon = Icons.Rounded.ContentCopy,
                                        onClick = { copyToClip("WhatsApp Copy", camp.whatsappCopy) },
                                    )
                                    DiyaPrimaryButton(
                                        text = "WhatsApp Share",
                                        icon = Icons.Rounded.Share,
                                        onClick = { viewModel.sendWhatsAppMessageDirect("", camp.whatsappCopy) },
                                    )
                                }
                            }
                        }

                        MarketingCard(
                            title = "Hashtags & SEO Keywords",
                            body = "${camp.hashtags}\n\nSEO: ${camp.seoKeywords}",
                            onCopy = { copyToClip("SEO & Hashtags", "${camp.hashtags}\n${camp.seoKeywords}") },
                        )

                        DiyaGroupedCard {
                            Column(
                                modifier = Modifier.padding(DiyaTokens.CardPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "AI Poster Prompt",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DiyaTextPrimary,
                                )
                                Text(
                                    text = camp.imagePrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextSecondary,
                                )
                                DiyaPrimaryButton(
                                    text = "Generate Poster Image",
                                    icon = Icons.Rounded.Image,
                                    onClick = {
                                        onDismiss()
                                        viewModel.triggerImageGeneration(camp.imagePrompt, preferChatGptApp = false)
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun MarketingCard(
    title: String,
    body: String,
    onCopy: () -> Unit,
) {
    DiyaGroupedCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = DiyaTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy $title",
                        tint = DiyaTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            DiyaInsetDivider(insetStart = false)
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = DiyaTextSecondary,
                modifier = Modifier.padding(DiyaTokens.CardPadding),
            )
        }
    }
}
