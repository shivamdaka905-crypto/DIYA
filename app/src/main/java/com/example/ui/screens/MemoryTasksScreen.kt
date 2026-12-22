package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.ReminderRepeat
import com.example.data.VoiceMacro
import com.example.ui.DiyaViewModel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import com.example.R
import com.example.ui.components.DiyaChip
import com.example.ui.components.DiyaEmptyState
import com.example.ui.components.DiyaGroupedCard
import com.example.ui.components.DiyaHeroBannerCard
import com.example.ui.components.DiyaIconBadge
import com.example.ui.components.DiyaInsetDivider
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaScreenTitleBlock
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaStatusBanner
import com.example.ui.components.DiyaSwitch
import com.example.ui.components.DiyaTextField
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaOnGold
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryTasksScreen(viewModel: DiyaViewModel) {
    val config by viewModel.config.collectAsState()
    val memories by viewModel.memories.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val macros by viewModel.macros.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var macroToRun by remember { mutableStateOf<VoiceMacro?>(null) }
    var macroParamInput by remember { mutableStateOf("") }

    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    Scaffold(
        containerColor = DiyaBackground,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = DiyaObsidian,
                contentColor = DiyaGoldBright,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(6.dp, 8.dp, 6.dp, 6.dp),
                modifier = Modifier.testTag("memory_tasks_add_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add item")
            }
        },
    ) { innerPadding ->
        DiyaLuxuryBackdrop(imageAlpha = 0.50f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = DiyaTokens.ScreenPadding, vertical = 14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .align(Alignment.CenterHorizontally),
                ) {
                    DiyaScreenTitleBlock(
                        title = "Yaadein & Kaam",
                        subtitle = "${config.assistantName} jo yaad rakhti hai, reminders aur voice shortcuts",
                    )

                    Spacer(Modifier.height(14.dp))
                    DiyaHeroBannerCard(
                        imageRes = R.drawable.img_diya_hero_gold_1797741776172,
                        eyebrow = "Memory Vault",
                        title = "${memories.size} Yaadein • ${reminders.size} Tasks",
                        subtitle = "Synced reminders, rules & shortcuts",
                    )

                    Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Yaadein", "Reminders", "Shortcuts", "My Rules").forEachIndexed { idx, label ->
                        DiyaChip(
                            label = label,
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                        )
                    }
                }

                if (statusBanner != null) {
                    Spacer(Modifier.height(12.dp))
                    DiyaStatusBanner(text = statusBanner!!, isError = false)
                }

                Spacer(Modifier.height(16.dp))

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (selectedTab) {
                        // YAADEIN (MEMORIES)
                        0 -> {
                            if (memories.isEmpty()) {
                                item {
                                    DiyaEmptyState(
                                        icon = Icons.Rounded.Psychology,
                                        title = "Abhi koi yaad save nahi hai",
                                        subtitle = "Diya se bolo: \"Yaad rakho meri bike ki chaabi almari me hai\" ya + dabao.",
                                    )
                                }
                            } else {
                                item {
                                    DiyaGroupedCard {
                                        memories.forEachIndexed { idx, mem ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = DiyaTokens.RowMinHeight)
                                                    .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                DiyaIconBadge(icon = Icons.Rounded.Psychology)
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = mem.title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = DiyaTextPrimary,
                                                    )
                                                    Text(
                                                        text = mem.content,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = DiyaTextSecondary,
                                                    )
                                                }
                                                IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete",
                                                        tint = DiyaTextTertiary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                            if (idx < memories.lastIndex) {
                                                DiyaInsetDivider(insetStart = true)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // REMINDERS
                        1 -> {
                            if (reminders.isEmpty()) {
                                item {
                                    DiyaEmptyState(
                                        icon = Icons.Rounded.Alarm,
                                        title = "Koi reminder nahi hai",
                                        subtitle = "Bolo \"Mujhe 15 min baad call karne ka reminder lagao\" ya + dabao.",
                                    )
                                }
                            } else {
                                item {
                                    DiyaGroupedCard {
                                        reminders.forEachIndexed { idx, rem ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = DiyaTokens.RowMinHeight)
                                                    .clickable { viewModel.toggleReminder(rem) }
                                                    .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                IconButton(onClick = { viewModel.toggleReminder(rem) }) {
                                                    Icon(
                                                        imageVector = if (rem.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                        contentDescription = "Toggle done",
                                                        tint = if (rem.completed) DiyaSuccess else DiyaGold,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = rem.title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = if (rem.completed) DiyaTextTertiary else DiyaTextPrimary,
                                                        textDecoration = if (rem.completed) TextDecoration.LineThrough else null,
                                                    )
                                                    Text(
                                                        text = timeFmt.format(Date(rem.dueAtMillis)),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (rem.completed) DiyaTextTertiary else DiyaTextSecondary,
                                                    )
                                                }
                                                IconButton(onClick = { viewModel.deleteReminder(rem.id) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete",
                                                        tint = DiyaTextTertiary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                            if (idx < reminders.lastIndex) {
                                                DiyaInsetDivider(insetStart = true)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // SHORTCUTS (MACROS — human friendly!)
                        2 -> {
                            item {
                                DiyaGroupedCard {
                                    macros.forEachIndexed { idx, macro ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = DiyaTokens.RowMinHeight)
                                                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            DiyaIconBadge(icon = Icons.Rounded.Bolt, active = macro.enabled)
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = macro.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = DiyaTextPrimary,
                                                )
                                                Text(
                                                    text = macro.intent,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = DiyaTextSecondary,
                                                )
                                            }
                                            IconButton(onClick = {
                                                if (macro.paramsCsv.isNullOrBlank()) {
                                                    viewModel.runMacro(macro, "")
                                                } else {
                                                    macroParamInput = ""
                                                    macroToRun = macro
                                                }
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = "Run shortcut",
                                                    tint = DiyaGold,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                            DiyaSwitch(
                                                checked = macro.enabled,
                                                onCheckedChange = { viewModel.toggleMacro(macro) },
                                            )
                                        }
                                        if (idx < macros.lastIndex) {
                                            DiyaInsetDivider(insetStart = true)
                                        }
                                    }
                                }
                            }
                        }

                        // MY RULES (Maya shell_rules_*)
                        else -> {
                            if (config.customRules.isEmpty()) {
                                item {
                                    DiyaEmptyState(
                                        icon = Icons.Rounded.Rule,
                                        title = "Abhi koi personal rule nahi hai",
                                        subtitle = "Jaise: \"Hamesha chhote jawab dena\", \"Mujhe Boss bulana\", ya Diya se bolo \"Ab se hamesha...\"",
                                    )
                                }
                            } else {
                                item {
                                    DiyaGroupedCard {
                                        config.customRules.forEachIndexed { idx, rule ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = DiyaTokens.RowMinHeight)
                                                    .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                DiyaIconBadge(icon = Icons.Rounded.Rule)
                                                Text(
                                                    text = rule,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = DiyaTextPrimary,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                IconButton(onClick = { viewModel.removeCustomRule(rule) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete rule",
                                                        tint = DiyaTextTertiary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                            if (idx < config.customRules.lastIndex) {
                                                DiyaInsetDivider(insetStart = true)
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
        }
    }

    // Add dialog tailored per active tab
    if (showAddDialog) {
        when (selectedTab) {
            0 -> {
                var title by remember { mutableStateOf("") }
                var content by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showAddDialog = false },
                    containerColor = DiyaSurface,
                    shape = RoundedCornerShape(DiyaTokens.SheetRadius),
                    title = { Text("Nayi Yaad Jodo", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            DiyaTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = "Title (e.g. Wi-Fi Password)",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DiyaTextField(
                                value = content,
                                onValueChange = { content = it },
                                label = "Detail",
                                singleLine = false,
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    confirmButton = {
                        DiyaPrimaryButton(
                            text = "Save",
                            onClick = {
                                if (title.isNotBlank() && content.isNotBlank()) {
                                    viewModel.addMemory(title, content, "Personal", 4)
                                    showAddDialog = false
                                }
                            },
                        )
                    },
                    dismissButton = {
                        DiyaSecondaryButton(text = "Cancel", onClick = { showAddDialog = false })
                    },
                )
            }
            1 -> {
                var title by remember { mutableStateOf("") }
                var mins by remember { mutableStateOf("15") }
                AlertDialog(
                    onDismissRequest = { showAddDialog = false },
                    containerColor = DiyaSurface,
                    shape = RoundedCornerShape(DiyaTokens.SheetRadius),
                    title = { Text("Naya Reminder", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            DiyaTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = "Kya yaad dilana hai?",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DiyaTextField(
                                value = mins,
                                onValueChange = { mins = it.filter { c -> c.isDigit() } },
                                label = "Kitne minute baad?",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    confirmButton = {
                        DiyaPrimaryButton(
                            text = "Set Reminder",
                            onClick = {
                                if (title.isNotBlank()) {
                                    viewModel.addReminder(title, mins.toIntOrNull() ?: 15, ReminderRepeat.ONCE, null)
                                    showAddDialog = false
                                }
                            },
                        )
                    },
                    dismissButton = {
                        DiyaSecondaryButton(text = "Cancel", onClick = { showAddDialog = false })
                    },
                )
            }
            2 -> {
                var name by remember { mutableStateOf("") }
                var appName by remember { mutableStateOf("WhatsApp") }
                AlertDialog(
                    onDismissRequest = { showAddDialog = false },
                    containerColor = DiyaSurface,
                    shape = RoundedCornerShape(DiyaTokens.SheetRadius),
                    title = { Text("Naya Shortcut", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            DiyaTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = "Shortcut naam",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DiyaTextField(
                                value = appName,
                                onValueChange = { appName = it },
                                label = "Kaun sa app kholna hai?",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    confirmButton = {
                        DiyaPrimaryButton(
                            text = "Save",
                            onClick = {
                                if (name.isNotBlank()) {
                                    val steps = """[{"tool":"open_app_by_name","args":{"name":"$appName"}}]"""
                                    viewModel.createMacro(name, "Open $appName automatically", name, steps)
                                    showAddDialog = false
                                }
                            },
                        )
                    },
                    dismissButton = {
                        DiyaSecondaryButton(text = "Cancel", onClick = { showAddDialog = false })
                    },
                )
            }
            else -> {
                var rule by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showAddDialog = false },
                    containerColor = DiyaSurface,
                    shape = RoundedCornerShape(DiyaTokens.SheetRadius),
                    title = { Text("Naya Rule Jodo", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
                    text = {
                        DiyaTextField(
                            value = rule,
                            onValueChange = { rule = it },
                            label = "Jaise: Hamesha chhote jawab dena",
                            singleLine = false,
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    confirmButton = {
                        DiyaPrimaryButton(
                            text = "Add Rule",
                            onClick = {
                                if (rule.isNotBlank()) {
                                    viewModel.addCustomRule(rule)
                                    showAddDialog = false
                                }
                            },
                        )
                    },
                    dismissButton = {
                        DiyaSecondaryButton(text = "Cancel", onClick = { showAddDialog = false })
                    },
                )
            }
        }
    }

    macroToRun?.let { macro ->
        AlertDialog(
            onDismissRequest = { macroToRun = null },
            containerColor = DiyaSurface,
            shape = RoundedCornerShape(DiyaTokens.SheetRadius),
            title = { Text("${macro.name} chalayein", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
            text = {
                DiyaTextField(
                    value = macroParamInput,
                    onValueChange = { macroParamInput = it },
                    label = macro.paramsCsv ?: "Prompt",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                DiyaPrimaryButton(
                    text = "Run",
                    onClick = {
                        val m = macro
                        val p = macroParamInput
                        macroToRun = null
                        viewModel.runMacro(m, p)
                    },
                )
            },
            dismissButton = {
                DiyaSecondaryButton(text = "Cancel", onClick = { macroToRun = null })
            },
        )
    }
}
