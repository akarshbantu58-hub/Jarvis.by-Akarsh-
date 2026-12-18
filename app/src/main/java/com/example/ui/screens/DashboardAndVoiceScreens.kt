package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.JarvisCoreState
import com.example.settings.AssistantLanguage
import com.example.ui.JarvisViewModel
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.JarvisCoreOrb
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: JarvisViewModel,
    onOpenVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenOverlayConfig: () -> Unit,
    onOpenAccessibilitySetup: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val voiceLevel by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val wakeLevel by viewModel.wakeWordAudioLevel.collectAsStateWithLifecycle()
    val activeTask by viewModel.activeTask.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val overlayActive by viewModel.overlayActive.collectAsStateWithLifecycle()

    var quickCommand by remember { mutableStateOf("") }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsAndTelemetry()
        if (granted) viewModel.startVoiceCommandCapture()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero HUD Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_jarvis_banner_1797603003680),
                    contentDescription = "JARVIS HUD backdrop",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.30f)
                )
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "HELLO, ${settings.preferredName.uppercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "JARVIS Command Core",
                                style = MaterialTheme.typography.headlineMedium
                            )
                        }
                        StatusPill(
                            label = if (wakeRunning) "WAKE READY" else "ON DEMAND",
                            active = wakeRunning
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    JarvisCoreOrb(
                        state = coreState,
                        audioLevel = maxOf(voiceLevel, wakeLevel),
                        taskProgress = activeTask?.progressFraction ?: 0f,
                        intensity = settings.animationIntensity,
                        size = 186.dp,
                        onClick = {
                            if (permissions.firstOrNull()?.isGranted == true) {
                                viewModel.startVoiceCommandCapture()
                            } else {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (permissions.firstOrNull()?.isGranted == true) {
                                    viewModel.startVoiceCommandCapture()
                                    onOpenVoice()
                                } else {
                                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_speak_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Speak")
                            Spacer(Modifier.width(6.dp))
                            Text("Speak")
                        }
                        FilledTonalButton(
                            onClick = {
                                if (overlayActive) viewModel.toggleOverlay(context, false)
                                else viewModel.launchSiriOverlayPanel(context)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_overlay_button")
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = "Siri Overlay")
                            Spacer(Modifier.width(6.dp))
                            Text(if (overlayActive) "Hide Orb" else "Siri Overlay")
                        }
                    }
                }
            }

            val isDefaultAssistant = permissions.firstOrNull {
                it.kind == com.example.core.PermissionKind.DEFAULT_ASSISTANT
            }?.isGranted == true
            if (!isDefaultAssistant) {
                JarvisGlassCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Set as Default Assistant", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Summon JARVIS like Siri from the Android power button or corner swipe.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val roleIntent = viewModel.getDefaultAssistantRoleIntent()
                                if (roleIntent != null) {
                                    context.startActivity(roleIntent)
                                } else {
                                    viewModel.openDefaultAssistantSettings(context)
                                }
                            },
                            modifier = Modifier.testTag("dashboard_set_default_assistant_button")
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }

            FirebaseNoticeBanner()

            // Quick Command Input
            JarvisGlassCard {
                Text("Autonomous Command, Virtual Tap & Search", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quickCommand,
                        onValueChange = { quickCommand = it },
                        placeholder = { Text("e.g. Tap Search, Search YouTube for GTA 6...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_command_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (quickCommand.isNotBlank()) {
                                viewModel.sendCommand(quickCommand, speakReply = true)
                                quickCommand = ""
                                onOpenTasks()
                            }
                        },
                        modifier = Modifier.testTag("dashboard_send_command_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Run command",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val samples = listOf(
                        "Tap Search",
                        "Open YouTube and search for GTA 6",
                        "Open WhatsApp and prepare a message to Tarun saying I will come tomorrow",
                        "Open Instagram and search for @example, find its first reel and prepare a comment saying super",
                        "Open my browser and search for the latest Android news",
                        "Scroll down",
                        "Read my screen"
                    )
                    samples.forEach { sample ->
                        AssistChip(
                            onClick = {
                                viewModel.sendCommand(sample, speakReply = false)
                                onOpenTasks()
                            },
                            label = {
                                Text(
                                    sample.take(34) + if (sample.length > 34) "..." else "",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            // Live Task Card
            JarvisGlassCard(highlightBorder = activeTask != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live Autonomous Operator", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onOpenTasks) { Text("Task HUD") }
                }
                Spacer(modifier = Modifier.height(6.dp))
                val task = activeTask
                if (task == null) {
                    Text(
                        text = "No autonomous task active. Speak or choose a command above to launch multi-step phone execution.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(text = task.instruction, style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { task.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${task.targetApp} • ${task.status.name} • ${task.currentStepTitle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // System Status & Telemetry Strip
            JarvisGlassCard {
                Text("System Readiness & Hardware", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${telemetry.manufacturer} ${telemetry.model} • Android ${telemetry.androidVersion} • ${telemetry.abi} • RAM ${telemetry.availableRamMb}/${telemetry.totalRamMb} MB • Battery ${telemetry.batteryPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier.weight(1f)
                    ) { Text("Permissions") }
                    OutlinedButton(
                        onClick = onOpenAccessibilitySetup,
                        modifier = Modifier.weight(1f)
                    ) { Text("Accessibility") }
                    OutlinedButton(
                        onClick = onOpenOverlayConfig,
                        modifier = Modifier.weight(1f)
                    ) { Text("Overlay") }
                    OutlinedButton(
                        onClick = onOpenChat,
                        modifier = Modifier.weight(1f)
                    ) { Text("Chat") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val isListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partial by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val rms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val wakeLevel by viewModel.wakeWordAudioLevel.collectAsStateWithLifecycle()
    val wakeServiceRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val wakeWordState by viewModel.wakeWordState.collectAsStateWithLifecycle()

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsAndTelemetry()
        if (granted) viewModel.startVoiceCommandCapture()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Hands-Free Voice HUD", style = MaterialTheme.typography.headlineMedium)

            JarvisCoreOrb(
                state = coreState,
                audioLevel = maxOf(rms, wakeLevel),
                intensity = settings.animationIntensity,
                size = 216.dp,
                onClick = {
                    if (isListening) viewModel.stopVoiceListening()
                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            )

            JarvisGlassCard(highlightBorder = isListening || isSpeaking) {
                Text(
                    text = when {
                        isListening -> "Listening (${settings.language.displayName})..."
                        isSpeaking -> "Speaking response..."
                        else -> "Tap Speak or enable \"${settings.wakePhrase}\" foreground detection"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                if (partial.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Transcript: \"$partial\"", style = MaterialTheme.typography.bodyLarge)
                }
                if (!voiceError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = voiceError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (isListening) viewModel.stopVoiceListening()
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_mic_toggle_button")
                    ) {
                        Icon(if (isListening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = "Toggle Mic")
                        Spacer(Modifier.width(6.dp))
                        Text(if (isListening) "Stop Mic" else "Speak Now")
                    }
                    OutlinedButton(
                        onClick = { viewModel.stopSpeaking() },
                        enabled = isSpeaking,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.VolumeOff, contentDescription = "Stop speaking")
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Voice")
                    }
                }
            }

            JarvisGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wake-Word Foreground Service", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Phrase: \"${settings.wakePhrase}\" • Status: ${wakeWordState.name} (Service ${if (wakeServiceRunning) "Running" else "Stopped"})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = wakeServiceRunning,
                        onCheckedChange = { enabled ->
                            viewModel.toggleWakeWordService(context, enabled)
                        },
                        modifier = Modifier.testTag("wakeword_service_switch")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Screen-Off Wake Word", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Hold a lightweight CPU wake lock so \"${settings.wakePhrase}\" wakes the Liquid Glass Siri sheet even when the screen is off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.screenOffWakeEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.setScreenOffWakeEnabled(context, enabled)
                        },
                        modifier = Modifier.testTag("screen_off_wake_switch")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.openBatteryOptimizationSettings(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Unrestricted Battery (Required for Screen-Off Wake)")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("Recognition & Voice Language", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistantLanguage.entries.forEach { lang ->
                        AssistChip(
                            onClick = { viewModel.setLanguage(lang) },
                            label = {
                                Text(
                                    if (settings.language == lang) "✓ ${lang.displayName}" else lang.displayName
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatScreen(viewModel: JarvisViewModel) {
    val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val selectedPhoto by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    var inputText by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> viewModel.setSelectedPhoto(uri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("JARVIS Assistant Thread", style = MaterialTheme.typography.headlineSmall)
                Row {
                    IconButton(onClick = { viewModel.inspectCurrentScreen() }) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Read screen context")
                    }
                    IconButton(onClick = { viewModel.clearHistory() }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat history")
                    }
                }
            }

            FirebaseNoticeBanner(modifier = Modifier.padding(vertical = 8.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        JarvisGlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "JARVIS ready",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Ask JARVIS a question, attach an image, inspect your screen, or trigger an autonomous multi-step app command.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "USER"
                    JarvisGlassCard(highlightBorder = isUser) {
                        Text(
                            text = if (isUser) "YOU" else "J.A.R.V.I.S.",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isUser) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = msg.text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (selectedPhoto != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = selectedPhoto,
                        contentDescription = "Attached image",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(MaterialTheme.shapes.small),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Image attached for context", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = { viewModel.setSelectedPhoto(null) }) {
                        Text("Remove")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach image")
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask JARVIS or give a command...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            viewModel.sendCommand(inputText, speakReply = false)
                            inputText = ""
                        }
                    },
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
