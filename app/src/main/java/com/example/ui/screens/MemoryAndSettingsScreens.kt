package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.SupportedGeminiModels
import com.example.database.MemoryCategory
import com.example.database.MemoryEntity
import com.example.settings.AccentPreset
import com.example.settings.AnimationIntensity
import com.example.settings.AssistantLanguage
import com.example.settings.ListeningMode
import com.example.settings.ThemeMode
import com.example.ui.JarvisViewModel
import com.example.ui.components.ConnectionStatusCard
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.JarvisGlassCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryManagerScreen(viewModel: JarvisViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf(MemoryCategory.INSTRUCTION) }
    var keyInput by remember { mutableStateOf("") }
    var valueInput by remember { mutableStateOf("") }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }

    editingMemory?.let { mem ->
        var editKey by remember(mem) { mutableStateOf(mem.key) }
        var editVal by remember(mem) { mutableStateOf(mem.value) }
        AlertDialog(
            onDismissRequest = { editingMemory = null },
            title = { Text("Edit Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editKey, onValueChange = { editKey = it }, label = { Text("Key") })
                    OutlinedTextField(value = editVal, onValueChange = { editVal = it }, label = { Text("Value") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateMemory(mem.copy(key = editKey, value = editVal))
                    editingMemory = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingMemory = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
            Text("Personal Memory (Room Local)", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(10.dp))

            JarvisGlassCard(highlightBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Personal Memory", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Sensitive passwords, PINs, OTPs, and card data are automatically blocked.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.memoryEnabled,
                        onCheckedChange = { viewModel.setMemoryEnabled(it) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemoryCategory.entries.forEach { cat ->
                        AssistChip(
                            onClick = { selectedCategory = cat },
                            label = { Text(if (selectedCategory == cat) "✓ ${cat.name}" else cat.name) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("Memory Label (e.g. Project Goal)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = valueInput,
                    onValueChange = { valueInput = it },
                    label = { Text("Memory Detail") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.saveMemory(selectedCategory, keyInput, valueInput)
                            keyInput = ""
                            valueInput = ""
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_memory_button")
                    ) { Text("Save Memory") }
                    OutlinedButton(
                        onClick = { viewModel.clearAllPersonalData() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Wipe All Data") }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(memories, key = { it.id }) { mem ->
                    JarvisGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mem.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(mem.key, style = MaterialTheme.typography.titleMedium)
                                Text(mem.value, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row {
                                IconButton(onClick = { editingMemory = mem }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit memory")
                                }
                                IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete memory")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsHubScreen(
    viewModel: JarvisViewModel,
    onOpenPermissions: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenVoiceSetup: () -> Unit = {},
    onOpenOAuth: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenCloudControl: () -> Unit = {},
    onOpenElevenLabs: () -> Unit = {},
    onOpenCreativeStudio: () -> Unit = {},
    onOpenTaskDetail: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val statuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val overlayActive by viewModel.overlayActive.collectAsStateWithLifecycle()
    val aiDiagnostics by viewModel.aiDiagnostics.collectAsStateWithLifecycle()

    var nameField by remember(settings.preferredName) { mutableStateOf(settings.preferredName) }
    var wakePhraseField by remember(settings.wakePhrase) { mutableStateOf(settings.wakePhrase) }
    var diagReport by remember { mutableStateOf(viewModel.buildDiagnosticReport()) }
    var customHex by remember { mutableStateOf("FFFF3B30") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("JARVIS Control Center & Settings", style = MaterialTheme.typography.headlineMedium)

            // Quick Navigation Cards
            JarvisGlassCard {
                Text("System Modules", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenPermissions) { Text("Permissions") }
                    OutlinedButton(onClick = onOpenMemory) { Text("Personal Memory") }
                    OutlinedButton(onClick = onOpenApps) { Text("App Integrations") }
                    OutlinedButton(onClick = onOpenOAuth, modifier = Modifier.testTag("settings_open_oauth_btn")) { Text("OAuth 2.0 Accounts") }
                    OutlinedButton(onClick = onOpenAccessibility) { Text("Accessibility") }
                    OutlinedButton(onClick = onOpenOverlay) { Text("Floating Orb") }
                    OutlinedButton(onClick = onOpenCloudControl, modifier = Modifier.testTag("settings_open_cloud_btn")) { Text("Cloud Updates") }
                    OutlinedButton(onClick = onOpenElevenLabs, modifier = Modifier.testTag("settings_open_elevenlabs_btn")) { Text("ElevenLabs Voice") }
                    OutlinedButton(onClick = onOpenCreativeStudio, modifier = Modifier.testTag("settings_open_studio_btn")) { Text("Creative Studio") }
                    OutlinedButton(onClick = onOpenTaskDetail, modifier = Modifier.testTag("settings_open_task_detail_btn")) { Text("Cross-App Monitor") }
                    OutlinedButton(onClick = onOpenVoiceSetup) { Text("Offline Voice") }
                    OutlinedButton(onClick = onOpenNotifications, modifier = Modifier.testTag("settings_open_notifications_btn")) { Text("Notifications") }
                    OutlinedButton(onClick = onOpenAbout, modifier = Modifier.testTag("settings_open_about_btn")) { Text("About & Play") }
                    OutlinedButton(onClick = { viewModel.openDefaultAssistantSettings(context) }) { Text("Default Assistant") }
                }
            }

            // Live AI Connector & Gemini Model Selection
            ConnectionStatusCard(
                diagnostics = aiDiagnostics,
                onTestConnection = { viewModel.testAiConnection() }
            )
            JarvisGlassCard(highlightBorder = aiDiagnostics.isHealthy) {
                Text("AI Connector • Gemini Models", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                FirebaseNoticeBanner()
                Spacer(modifier = Modifier.height(8.dp))
                Text("Preferred Model:", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupportedGeminiModels.catalog.forEach { model ->
                        AssistChip(
                            onClick = { viewModel.setGeminiModel(model.id) },
                            label = {
                                Text(if (settings.selectedGeminiModel == model.id) "✓ ${model.displayName}" else model.displayName)
                            }
                        )
                    }
                }
            }

            // Appearance & Theme & Accent Color Picker
            JarvisGlassCard {
                Text("Holographic Theme & Performance", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        AssistChip(
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(if (settings.themeMode == mode) "✓ ${mode.name} Theme" else "${mode.name} Theme") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Accent Color:", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AccentPreset.entries.filter { it != AccentPreset.CUSTOM }.forEach { preset ->
                        val color = Color(preset.primaryHex)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSizeCompat()
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (settings.accentPreset == preset) 3.dp else 1.dp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    shape = CircleShape
                                )
                                .semantics { contentDescription = "Accent color ${preset.label}" }
                                .clickable { viewModel.setAccentPreset(preset) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customHex,
                        onValueChange = { customHex = it.take(8) },
                        label = { Text("Custom ARGB Hex (e.g. FF00E5FF)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        customHex.toLongOrNull(16)?.let { viewModel.setCustomAccent(it) }
                    }) { Text("Apply") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Animation Intensity (Galaxy Tab A9 Optimization):", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimationIntensity.entries.forEach { intensity ->
                        AssistChip(
                            onClick = { viewModel.setAnimationIntensity(intensity) },
                            label = { Text(if (settings.animationIntensity == intensity) "✓ ${intensity.label}" else intensity.label) }
                        )
                    }
                }
            }

            // Voice, Wake-Word & Language
            JarvisGlassCard {
                Text("Voice & Wake-Word Settings", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { nameField = it },
                        label = { Text("Preferred User Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { viewModel.setPreferredName(nameField) }) { Text("Save") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = wakePhraseField,
                        onValueChange = { wakePhraseField = it },
                        label = { Text("Wake Phrase") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { viewModel.setWakePhrase(wakePhraseField) }) { Text("Set") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Wake Sensitivity: ${(settings.wakeWordSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.wakeWordSensitivity,
                    onValueChange = { viewModel.setWakeSensitivity(it) },
                    valueRange = 0.2f..0.95f
                )
                Text("Listening Mode:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListeningMode.entries.forEach { mode ->
                        AssistChip(
                            onClick = { viewModel.setListeningMode(mode) },
                            label = { Text(if (settings.listeningMode == mode) "✓ ${mode.label}" else mode.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Screen-Off Wake Word", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Keep microphone wake engine ready while display is off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.screenOffWakeEnabled,
                        onCheckedChange = { viewModel.setScreenOffWakeEnabled(context, it) }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { viewModel.openBatteryOptimizationSettings(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Unrestricted Battery for Screen-Off Wake")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Language:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistantLanguage.entries.forEach { lang ->
                        AssistChip(
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(if (settings.language == lang) "✓ ${lang.displayName}" else lang.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("TTS Speed: ${String.format("%.2f", settings.ttsSpeed)}x", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.ttsSpeed,
                    onValueChange = { viewModel.setTtsSpeed(it) },
                    valueRange = 0.6f..1.8f
                )
                Text("TTS Volume: ${(settings.ttsVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.ttsVolume,
                    onValueChange = { viewModel.setTtsVolume(it) },
                    valueRange = 0.2f..1.0f
                )
                Text("TTS Voice (${availableVoices.size} available):", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableVoices.take(6).forEach { voice ->
                        AssistChip(
                            onClick = { viewModel.setTtsVoice(voice) },
                            label = { Text(if (settings.ttsVoiceName == voice) "✓ ${voice.take(18)}" else voice.take(18)) }
                        )
                    }
                }
            }

            // Privacy & Security
            JarvisGlassCard {
                Text("Privacy & Security Controls", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Require Approval Before External Actions", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Always confirm before sending WhatsApp messages or posting on Instagram.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.requireConfirmationForExternalActions,
                        onCheckedChange = { viewModel.setRequireConfirmation(it) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.clearHistory() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Clear History") }
                    Button(
                        onClick = { viewModel.clearAllPersonalData() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) { Text("Delete Personal Data") }
                }
            }

            // Diagnostics & Error Report
            JarvisGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Diagnostics & Status", style = MaterialTheme.typography.titleMedium)
                    Row {
                        OutlinedButton(onClick = { diagReport = viewModel.buildDiagnosticReport() }) {
                            Text("Refresh")
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = {
                            val report = viewModel.buildDiagnosticReport()
                            diagReport = report
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("JARVIS Diagnostic Report", report))
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy diagnostic report")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val defaultAssistant = statuses.firstOrNull { it.kind == com.example.core.PermissionKind.DEFAULT_ASSISTANT }?.isGranted == true
                val accEnabled = statuses.firstOrNull { it.kind == com.example.core.PermissionKind.ACCESSIBILITY }?.isGranted == true
                Text(
                    text = "Wake Service: $wakeRunning • Overlay: $overlayActive • Accessibility: $accEnabled • Default Assistant: $defaultAssistant",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = diagReport,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // About JARVIS
            JarvisGlassCard {
                Text("About JARVIS AI", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "JARVIS AI v1.0 • Native Kotlin & Jetpack Compose • Optimized for ARM64 & 4 GB RAM (${telemetry.manufacturer} ${telemetry.model})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun Modifier.minimumInteractiveComponentSizeCompat(): Modifier = this
