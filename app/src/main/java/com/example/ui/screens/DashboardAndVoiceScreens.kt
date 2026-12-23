package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.JarvisCoreState
import com.example.core.PermissionKind
import com.example.settings.AssistantLanguage
import com.example.ui.JarvisViewModel
import com.example.ui.components.AgentStatusRow
import com.example.ui.components.AnimatedAIOrb
import com.example.ui.components.ConnectionStatusCard
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LiquidMetalSendButton
import com.example.ui.components.RainbowGlowButton
import com.example.ui.components.GlassSettingsPanel
import com.example.ui.components.GlassTextField
import com.example.ui.components.GlassToggle
import com.example.ui.components.StatusPill
import com.example.ui.components.VoiceWaveform
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun greetingForCurrentHour(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: JarvisViewModel,
    onOpenVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenOverlayConfig: () -> Unit,
    onOpenAccessibilitySetup: () -> Unit,
    onOpenAppConnect: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val isListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val voiceLevel by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val activeTask by viewModel.activeTask.collectAsStateWithLifecycle()
    val queuedTasks by viewModel.queuedTasks.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val weatherReport by viewModel.weatherReport.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val overlayActive by viewModel.overlayActive.collectAsStateWithLifecycle()
    val aiDiagnostics by viewModel.aiDiagnostics.collectAsStateWithLifecycle()

    var quickCommand by remember { mutableStateOf("") }
    var nowText by remember { mutableStateOf("") }
    var greetingText by remember { mutableStateOf(greetingForCurrentHour()) }

    LaunchedEffect(Unit) {
        val dateFmt = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault())
        while (true) {
            nowText = dateFmt.format(Date())
            greetingText = greetingForCurrentHour()
            delay(30_000L)
        }
    }

    val micGranted = permissions.firstOrNull { it.kind == PermissionKind.MICROPHONE }?.isGranted == true
    val isOnline = !telemetry.networkStatus.contains("offline", ignoreCase = true) &&
        !telemetry.networkStatus.contains("none", ignoreCase = true)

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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Minimal futuristic status strip: Date/Time + Online/Offline + Mic status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = nowText.ifBlank { "Ready" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactStatusChip(
                        icon = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                        label = if (isOnline) "Online" else "Offline",
                        tint = if (isOnline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                    )
                    CompactStatusChip(
                        icon = if (isListening || wakeRunning) Icons.Default.Mic else Icons.Default.MicOff,
                        label = when {
                            isListening -> "Listening"
                            wakeRunning -> "Wake On"
                            micGranted -> "Mic Ready"
                            else -> "Mic Off"
                        },
                        tint = if (isListening || wakeRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Hero Center Stage: Greeting + Large Animated AI Orb + Real Waveform
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = greetingText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "I'm JARVIS",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "How can I help?",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))

                AnimatedAIOrb(
                    state = coreState,
                    audioLevel = if (isListening) voiceLevel else 0f,
                    taskProgress = activeTask?.progressFraction ?: 0f,
                    intensity = settings.animationIntensity,
                    size = 216.dp,
                    onClick = {
                        if (micGranted) {
                            viewModel.startVoiceCommandCapture()
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))
                VoiceWaveform(
                    isActive = isListening,
                    audioLevel = voiceLevel,
                    isSpeaking = isSpeaking,
                    barCount = 24,
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(34.dp)
                )

                if (coreState == JarvisCoreState.THINKING || coreState == JarvisCoreState.EXECUTING) {
                    Spacer(modifier = Modifier.height(6.dp))
                    AgentStatusRow(
                        label = if (coreState == JarvisCoreState.THINKING) "Calculating..." else "Executing...",
                        orbSize = 40.dp,
                        active = true
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                RainbowGlowButton(
                    text = "Think with AI",
                    onClick = onOpenChat,
                    intensity = settings.animationIntensity,
                    modifier = Modifier.fillMaxWidth(0.72f),
                    testTag = "dashboard_think_with_ai_button"
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassButton(
                        onClick = {
                            if (micGranted) {
                                viewModel.startVoiceCommandCapture()
                                onOpenVoice()
                            } else {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        primary = true,
                        modifier = Modifier.weight(1f),
                        testTag = "dashboard_speak_button"
                    ) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "Speak",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Speak", color = Color.White)
                    }
                    GlassButton(
                        onClick = {
                            if (overlayActive) viewModel.toggleOverlay(context, false)
                            else viewModel.launchSiriOverlayPanel(context)
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "dashboard_overlay_button"
                    ) {
                        Icon(
                            Icons.Default.Layers,
                            contentDescription = "Floating Orb",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (overlayActive) "Hide Orb" else "Floating Orb")
                    }
                }
            }

            // 3. Quick Utility Buttons: History & Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f),
                    testTag = "dashboard_history_button"
                ) {
                    Icon(Icons.Default.History, contentDescription = "History", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("History")
                }
                GlassButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                    testTag = "dashboard_settings_button"
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settings")
                }
            }

            // 4. Liquid Glass 2x2 Status Grid: Weather, Tasks, Reminders, AI Status
            val pendingReminders = reminders.count { !it.isCompleted }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardMetricGlassCard(
                    icon = Icons.Default.Cloud,
                    title = "Weather",
                    value = weatherReport?.let { "${it.temperatureC}°C" } ?: "Tap to load",
                    subtitle = weatherReport?.conditionLabel ?: settings.manualWeatherCity.ifBlank { "Open Tools" },
                    onClick = onOpenTools,
                    modifier = Modifier.weight(1f)
                )
                DashboardMetricGlassCard(
                    icon = Icons.Default.PlayCircle,
                    title = "Tasks",
                    value = if (activeTask != null) "1 Active" else "${queuedTasks.size} Queued",
                    subtitle = activeTask?.targetApp ?: "All clear",
                    onClick = onOpenTasks,
                    highlight = activeTask != null,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardMetricGlassCard(
                    icon = Icons.Default.NotificationsActive,
                    title = "Reminders",
                    value = "$pendingReminders Pending",
                    subtitle = reminders.firstOrNull { !it.isCompleted }?.title ?: "No alerts due",
                    onClick = onOpenTools,
                    modifier = Modifier.weight(1f)
                )
                DashboardMetricGlassCard(
                    icon = Icons.Default.AutoAwesome,
                    title = "AI Status",
                    value = aiDiagnostics.status.label,
                    subtitle = aiDiagnostics.activeModel,
                    onClick = { viewModel.testAiConnection() },
                    highlight = aiDiagnostics.isHealthy,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live, truthful AI Connector diagnostics card with Test Connection button
            ConnectionStatusCard(
                diagnostics = aiDiagnostics,
                onTestConnection = { viewModel.testAiConnection() }
            )

            // 5. Recent Conversation Preview
            GlassCard(onClick = onOpenChat) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Conversation", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Open Chat",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val recent = chatMessages.takeLast(2)
                if (recent.isEmpty()) {
                    Text(
                        text = "No messages yet. Say \"Hey JARVIS\" or type a command below to start.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recent.forEach { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = if (msg.role == "USER") "You:" else "JARVIS:",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.role == "USER") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(52.dp)
                            )
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 6. Quick Command Capsule
            GlassCard {
                Text("Ask JARVIS or Run a Phone Command", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                GlassTextField(
                    value = quickCommand,
                    onValueChange = { quickCommand = it },
                    placeholder = "e.g. Tap Search, Search YouTube for GTA 6...",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (quickCommand.isNotBlank()) {
                                viewModel.sendCommand(quickCommand, speakReply = true)
                                quickCommand = ""
                                onOpenChat()
                            }
                        }
                    ),
                    trailingIcon = {
                        LiquidMetalSendButton(
                            onClick = {
                                if (quickCommand.isNotBlank()) {
                                    viewModel.sendCommand(quickCommand, speakReply = true)
                                    quickCommand = ""
                                    onOpenChat()
                                }
                            },
                            enabled = quickCommand.isNotBlank(),
                            size = 48.dp,
                            contentDescriptionLabel = "Send command",
                            testTag = "dashboard_send_command_button"
                        )
                    },
                    testTag = "dashboard_command_input"
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Tap Search",
                        "Open YouTube and search for GTA 6",
                        "Read my screen",
                        "Scroll down"
                    ).forEach { sample ->
                        AssistChip(
                            onClick = {
                                viewModel.sendCommand(sample, speakReply = false)
                                onOpenTasks()
                            },
                            label = {
                                Text(sample, style = MaterialTheme.typography.labelSmall)
                            }
                        )
                    }
                    AssistChip(
                        onClick = onOpenAppConnect,
                        label = { Text("App Connect (105)", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // 7. Default Assistant Callout (only shown if not yet set)
            val isDefaultAssistant = permissions.firstOrNull {
                it.kind == PermissionKind.DEFAULT_ASSISTANT
            }?.isGranted == true
            if (!isDefaultAssistant) {
                GlassCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Set as Default Assistant", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Summon JARVIS from Android power button or corner swipe.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        GlassButton(
                            onClick = {
                                val roleIntent = viewModel.getDefaultAssistantRoleIntent()
                                if (roleIntent != null) {
                                    context.startActivity(roleIntent)
                                } else {
                                    viewModel.openDefaultAssistantSettings(context)
                                }
                            },
                            primary = true,
                            testTag = "dashboard_set_default_assistant_button"
                        ) {
                            Text("Enable", color = Color.White)
                        }
                    }
                }
            }

            // 8. System Setup Quick Links
            activeTask?.let { task ->
                GlassCard(highlightBorder = true, onClick = onOpenTasks) {
                    Text("Active Automation • ${task.targetApp}", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(task.currentStepTitle, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { task.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(onClick = onOpenPermissions, label = { Text("Permissions") })
                AssistChip(onClick = onOpenAccessibilitySetup, label = { Text("Accessibility") })
                AssistChip(onClick = onOpenOverlayConfig, label = { Text("Overlay Setup") })
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CompactStatusChip(
    icon: ImageVector,
    label: String,
    tint: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.36f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
    }
}

@Composable
private fun DashboardMetricGlassCard(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    onClick: () -> Unit,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        highlightBorder = highlight,
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val rms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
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
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StatusPill(
                label = when {
                    isListening -> "MICROPHONE ACTIVE"
                    isSpeaking -> "SPEAKING"
                    wakeServiceRunning -> "WAKE LISTENING (${settings.wakePhrase})"
                    else -> "STANDBY"
                },
                active = isListening || isSpeaking || wakeServiceRunning
            )

            AnimatedAIOrb(
                state = coreState,
                audioLevel = if (isListening) rms else 0f,
                intensity = settings.animationIntensity,
                size = 232.dp,
                onClick = {
                    if (isListening) viewModel.stopVoiceListening()
                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            )

            VoiceWaveform(
                isActive = isListening,
                audioLevel = rms,
                isSpeaking = isSpeaking,
                barCount = 30,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .height(48.dp)
            )

            GlassCard(highlightBorder = isListening || isSpeaking) {
                Text(
                    text = when {
                        streamingReply.isNotBlank() -> streamingReply
                        isListening -> "Listening (${settings.language.displayName})..."
                        isSpeaking -> "Speaking response..."
                        coreState == JarvisCoreState.THINKING -> "Thinking..."
                        coreState == JarvisCoreState.SUCCESS -> "Completed."
                        else -> "Tap Speak or enable \"${settings.wakePhrase}\" hands-free detection"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                if (partial.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "\"$partial\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (!voiceError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = voiceError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        onClick = {
                            if (isListening) viewModel.stopVoiceListening()
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        primary = true,
                        modifier = Modifier.weight(1f),
                        testTag = "voice_mic_toggle_button"
                    ) {
                        Icon(
                            if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = "Toggle Mic",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isListening) "Stop Mic" else "Speak Now", color = Color.White)
                    }
                    GlassButton(
                        onClick = { viewModel.stopSpeaking() },
                        enabled = isSpeaking,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.VolumeOff,
                            contentDescription = "Stop speaking",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Voice")
                    }
                }
            }

            GlassSettingsPanel(
                title = "Hands-Free Wake Engine",
                subtitle = "Phrase: \"${settings.wakePhrase}\" • ${wakeWordState.name}"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wake-Word Service", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (wakeServiceRunning) "Running in foreground notification" else "Stopped",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassToggle(
                        checked = wakeServiceRunning,
                        onCheckedChange = { viewModel.toggleWakeWordService(context, it) },
                        contentDescriptionLabel = "Toggle wake-word foreground service",
                        testTag = "wakeword_service_switch"
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Screen-Off Wake Word", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Keep wake detection ready while display is off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassToggle(
                        checked = settings.screenOffWakeEnabled,
                        onCheckedChange = { viewModel.setScreenOffWakeEnabled(context, it) },
                        contentDescriptionLabel = "Toggle screen-off wake word",
                        testTag = "screen_off_wake_switch"
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                GlassButton(
                    onClick = { viewModel.openBatteryOptimizationSettings(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Unrestricted Battery")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("Recognition & Voice Language", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistantLanguage.entries.forEach { lang ->
                        AssistChip(
                            onClick = { viewModel.setLanguage(lang) },
                            label = {
                                Text(if (settings.language == lang) "✓ ${lang.displayName}" else lang.displayName)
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
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val isListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val rms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val partial by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val selectedPhoto by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    var inputText by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> viewModel.setSelectedPhoto(uri) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsAndTelemetry()
        if (granted) viewModel.startVoiceCommandCapture()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxSize()) {
            // Top Animated Orb + Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedAIOrb(
                        state = coreState,
                        audioLevel = if (isListening) rms else 0f,
                        intensity = settings.animationIntensity,
                        size = 64.dp,
                        showLabel = false,
                        onClick = {
                            if (isListening) viewModel.stopVoiceListening()
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                    Column {
                        Text("J.A.R.V.I.S. Conversation", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when {
                                isListening -> "Listening..."
                                streamingReply.isNotBlank() -> "Responding..."
                                isSpeaking -> "Speaking..."
                                coreState == JarvisCoreState.THINKING -> "Thinking..."
                                else -> settings.selectedGeminiModel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row {
                    if (isSpeaking) {
                        IconButton(
                            onClick = { viewModel.stopSpeaking() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.VolumeOff, contentDescription = "Stop speaking")
                        }
                    }
                    IconButton(
                        onClick = { viewModel.inspectCurrentScreen() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Read screen context")
                    }
                    IconButton(
                        onClick = { viewModel.clearHistory() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat history")
                    }
                }
            }

            // Live waveform & speech transcription strip (shown smoothly when active)
            AnimatedVisibility(visible = isListening || isSpeaking || partial.isNotBlank()) {
                GlassCard(
                    modifier = Modifier.padding(top = 8.dp),
                    highlightBorder = isListening,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    VoiceWaveform(
                        isActive = isListening,
                        audioLevel = rms,
                        isSpeaking = isSpeaking,
                        barCount = 26,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )
                    if (partial.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "\"$partial\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            FirebaseNoticeBanner(modifier = Modifier.padding(vertical = 8.dp))

            // Conversation History
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty() && streamingReply.isBlank()) {
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "JARVIS ready",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Ask JARVIS anything, tap the mic for live speech-to-text, attach an image, or run a multi-step phone task.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "USER"
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically { it / 4 }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                        ) {
                            GlassCard(
                                highlightBorder = isUser,
                                cornerRadius = 22.dp,
                                contentPadding = PaddingValues(14.dp),
                                modifier = Modifier.fillMaxWidth(0.90f)
                            ) {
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
                }
                if (streamingReply.isNotBlank()) {
                    item(key = "streaming_reply") {
                        GlassCard(
                            highlightBorder = true,
                            cornerRadius = 22.dp,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth(0.90f)
                        ) {
                            Text(
                                text = "J.A.R.V.I.S. • LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = streamingReply, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            if (selectedPhoto != null) {
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(contentPadding = PaddingValues(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = selectedPhoto,
                            contentDescription = "Attached image",
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Image attached", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.weight(1f))
                        GlassButton(onClick = { viewModel.setSelectedPhoto(null) }) {
                            Text("Remove")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach image")
                }
                IconButton(
                    onClick = {
                        if (isListening) viewModel.stopVoiceListening()
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak message",
                        tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                GlassTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = "Ask JARVIS or give a command...",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                viewModel.sendCommand(inputText, speakReply = true)
                                inputText = ""
                            }
                        }
                    ),
                    modifier = Modifier.weight(1f),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (inputText.isNotBlank()) {
                                    viewModel.sendCommand(inputText, speakReply = true)
                                    inputText = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_send_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    testTag = "chat_input_field"
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
