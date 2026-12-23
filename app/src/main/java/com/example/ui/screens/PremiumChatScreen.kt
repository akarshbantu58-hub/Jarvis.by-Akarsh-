package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.JarvisCoreState
import com.example.database.ChatMessageEntity
import com.example.database.ConversationThreadEntity
import com.example.settings.ThemeMode
import com.example.ui.JarvisViewModel
import com.example.ui.components.AnimatedAIOrb
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.AgentStatusRow
import com.example.ui.components.AvatarShape
import com.example.ui.components.AvatarSize
import com.example.ui.components.GlassCard
import com.example.ui.components.JarvisAvatar
import com.example.ui.components.LiquidMetalSendButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.StatusPill
import com.example.ui.components.VoiceWaveform
import com.example.voice.VoiceModelStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PremiumChatScreen(
    viewModel: JarvisViewModel,
    onOpenVoiceSetup: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val avatarMood by viewModel.avatarMood.collectAsStateWithLifecycle()
    val isListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val rms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val neuralLevel by viewModel.neuralAudioLevel.collectAsStateWithLifecycle()
    val partial by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val messages by viewModel.activeThreadMessages.collectAsStateWithLifecycle()
    val threads by viewModel.conversationThreads.collectAsStateWithLifecycle()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val selectedPhoto by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    val voiceModelStatus by viewModel.neuralVoiceStatus.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showTools by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var threadSearch by remember { mutableStateOf("") }

    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> viewModel.setSelectedPhoto(uri) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadDocument(uri)
            viewModel.showBanner("Document attached for chat context.")
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsAndTelemetry()
        if (granted) viewModel.startVoiceCommandCapture()
    }

    val activeTitle = remember(threads, activeThreadId) {
        threads.firstOrNull { it.id == activeThreadId }?.title ?: "New Conversation"
    }

    LaunchedEffect(messages.size, streamingReply.length) {
        if (messages.isNotEmpty() || streamingReply.isNotBlank()) {
            val target = (messages.size + if (streamingReply.isNotBlank()) 1 else 0 - 1).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    val filteredThreads = remember(threads, threadSearch) {
        val q = threadSearch.trim().lowercase()
        if (q.isEmpty()) threads else threads.filter { it.title.lowercase().contains(q) }
    }

    if (showHistorySheet) {
        GlassBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            ConversationHistoryPanel(
                threads = filteredThreads,
                activeThreadId = activeThreadId,
                searchQuery = threadSearch,
                onSearchChange = { threadSearch = it },
                onNewChat = {
                    viewModel.startNewChatThread()
                    showHistorySheet = false
                },
                onSelectThread = { id ->
                    viewModel.selectChatThread(id)
                    showHistorySheet = false
                },
                onDeleteThread = { id -> viewModel.deleteChatThread(id) }
            )
            Spacer(Modifier.height(14.dp))
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding()) {
        val isTabletWide = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Permanent Conversation Sidebar on Wide Tablets
            if (isTabletWide) {
                Surface(
                    modifier = Modifier
                        .width(276.dp)
                        .fillMaxHeight()
                        .padding(start = 12.dp, top = 8.dp, bottom = 12.dp),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Box(modifier = Modifier.padding(14.dp)) {
                        ConversationHistoryPanel(
                            threads = filteredThreads,
                            activeThreadId = activeThreadId,
                            searchQuery = threadSearch,
                            onSearchChange = { threadSearch = it },
                            onNewChat = { viewModel.startNewChatThread() },
                            onSelectThread = { viewModel.selectChatThread(it) },
                            onDeleteThread = { viewModel.deleteChatThread(it) }
                        )
                    }
                }
            }

            // Main Chat Workspace
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                    // Header: Visualizer + Conversation Title + Voice Status + Actions
                    GlassCard(
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                JarvisAvatar(
                                    mood = avatarMood,
                                    size = AvatarSize.MD,
                                    shape = AvatarShape.SQUIRCLE,
                                    audioLevel = when {
                                        isListening -> rms
                                        isSpeaking -> neuralLevel.coerceAtLeast(0.42f)
                                        else -> 0f
                                    },
                                    onClick = {
                                        when {
                                            isSpeaking -> viewModel.stopSpeaking()
                                            isListening -> viewModel.stopVoiceListening()
                                            else -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier.testTag("chat_header_avatar")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            isListening -> "Listening..."
                                            coreState == JarvisCoreState.THINKING -> "Thinking..."
                                            streamingReply.isNotBlank() -> "Responding..."
                                            isSpeaking -> "Speaking..."
                                            else -> "Voice ready • ${avatarMood.label}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!isTabletWide) {
                                    IconButton(
                                        onClick = { showHistorySheet = true },
                                        modifier = Modifier.size(48.dp).testTag("chat_history_button")
                                    ) {
                                        Icon(Icons.Default.History, contentDescription = "Conversations")
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.startNewChatThread() },
                                    modifier = Modifier.size(48.dp).testTag("chat_new_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "New chat")
                                }
                                IconButton(
                                    onClick = {
                                        val next = if (settings.themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                                        viewModel.setThemeMode(next)
                                    },
                                    modifier = Modifier.size(48.dp).testTag("chat_theme_toggle")
                                ) {
                                    Icon(
                                        if (settings.themeMode == ThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "Toggle dark or light theme"
                                    )
                                }
                            }
                        }
                    }

                    // Non-blocking Optional Offline Voice Setup Pill
                    if (voiceModelStatus != VoiceModelStatus.READY) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenVoiceSetup() }
                                .testTag("chat_voice_setup_banner"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Offline Neural Voice: ${voiceModelStatus.label} — Tap to install or import",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text("Setup", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    // Live Voice Activity Strip (real mic RMS or real AudioTrack RMS)
                    AnimatedVisibility(visible = isListening || isSpeaking || partial.isNotBlank()) {
                        GlassCard(
                            modifier = Modifier.padding(top = 6.dp),
                            highlightBorder = isListening || isSpeaking,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VoiceWaveform(
                                    isActive = isListening || isSpeaking,
                                    audioLevel = if (isListening) rms else neuralLevel,
                                    isSpeaking = isSpeaking,
                                    barCount = 24,
                                    modifier = Modifier.weight(1f).height(30.dp)
                                )
                                if (isSpeaking) {
                                    IconButton(
                                        onClick = { viewModel.stopSpeaking() },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.VolumeOff, contentDescription = "Stop speaking")
                                    }
                                }
                            }
                            if (partial.isNotBlank()) {
                                Text("\"$partial\"", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Messages List
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        if (messages.isEmpty() && streamingReply.isBlank()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = "JARVIS ready",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        "How can I assist you?",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Chat uses online Gemini AI. Once installed, voice replies run 100% offline with Sherpa-ONNX.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(
                                            "Plan my afternoon productively",
                                            "Explain quantum computing simply",
                                            "Read my screen",
                                            "Write a concise follow-up email"
                                        ).forEach { prompt ->
                                            AssistChip(
                                                onClick = {
                                                    viewModel.sendCommandInActiveThread(prompt)
                                                },
                                                label = { Text(prompt, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(messages, key = { it.id }) { msg ->
                            val isUser = msg.role == "USER"
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn() + slideInVertically { it / 5 }
                            ) {
                                ChatMessageBubble(
                                    message = msg,
                                    isUser = isUser,
                                    isLastAssistant = !isUser && msg.id == messages.lastOrNull { it.role != "USER" }?.id,
                                    onCopy = { copyToClipboard(context, msg.text); viewModel.showBanner("Copied response.") },
                                    onShare = { shareText(context, msg.text) },
                                    onSpeak = { viewModel.speakTextOffline(msg.text) },
                                    onRegenerate = { viewModel.regenerateLastResponse() }
                                )
                            }
                        }

                        if (coreState == JarvisCoreState.THINKING && streamingReply.isBlank()) {
                            item(key = "thinking_spark_indicator") {
                                AgentStatusRow(
                                    label = "Calculating...",
                                    orbSize = 44.dp,
                                    active = true
                                )
                            }
                        }

                        if (streamingReply.isNotBlank()) {
                            item(key = "streaming_bubble") {
                                GlassCard(
                                    highlightBorder = true,
                                    cornerRadius = 22.dp,
                                    contentPadding = PaddingValues(14.dp),
                                    modifier = Modifier.fillMaxWidth(0.92f)
                                ) {
                                    AgentStatusRow(
                                        label = "Responding...",
                                        orbSize = 30.dp,
                                        active = true,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                    Text(streamingReply, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }

                    // Selected Photo Preview
                    if (selectedPhoto != null) {
                        GlassCard(
                            modifier = Modifier.padding(bottom = 6.dp),
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = selectedPhoto,
                                    contentDescription = "Attached image",
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Image attached", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { viewModel.setSelectedPhoto(null) }) { Text("Remove") }
                            }
                        }
                    }

                    // Expandable Tool Controls
                    AnimatedVisibility(visible = showTools) {
                        GlassCard(
                            modifier = Modifier.padding(bottom = 6.dp),
                            cornerRadius = 20.dp,
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AssistChip(
                                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Image") }
                                )
                                AssistChip(
                                    onClick = { docPicker.launch(arrayOf("text/*", "application/pdf")) },
                                    leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Document") }
                                )
                                AssistChip(
                                    onClick = { viewModel.inspectCurrentScreen() },
                                    leadingIcon = { Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Read Screen") }
                                )
                                AssistChip(
                                    onClick = onOpenVoiceSetup,
                                    leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Voice Model") }
                                )
                                AssistChip(
                                    onClick = onOpenSettings,
                                    leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Settings") }
                                )
                            }
                        }
                    }

                    // Large Rounded Composer
                    GlassCard(
                        cornerRadius = 28.dp,
                        highlightBorder = inputText.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { showTools = !showTools },
                                modifier = Modifier.size(48.dp).testTag("chat_expand_tools_button")
                            ) {
                                Icon(
                                    if (showTools) Icons.Default.Add else Icons.Default.AttachFile,
                                    contentDescription = "Expand tools"
                                )
                            }
                            GlassTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = "Message JARVIS...",
                                singleLine = false,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (inputText.isNotBlank()) {
                                            viewModel.sendCommandInActiveThread(inputText)
                                            inputText = ""
                                        }
                                    }
                                ),
                                modifier = Modifier.weight(1f),
                                testTag = "chat_input_field"
                            )
                            IconButton(
                                onClick = {
                                    if (isListening) viewModel.stopVoiceListening()
                                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier.size(48.dp).testTag("chat_mic_button")
                            ) {
                                Icon(
                                    if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = if (isListening) "Stop voice input" else "Voice input",
                                    tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                            LiquidMetalSendButton(
                                onClick = {
                                    if (inputText.isNotBlank()) {
                                        viewModel.sendCommandInActiveThread(inputText)
                                        inputText = ""
                                    }
                                },
                                enabled = inputText.isNotBlank(),
                                size = 48.dp,
                                contentDescriptionLabel = "Send message",
                                testTag = "chat_send_button"
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    isUser: Boolean,
    isLastAssistant: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSpeak: () -> Unit,
    onRegenerate: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        GlassCard(
            highlightBorder = isUser,
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(if (isUser) 0.85f else 0.94f)
        ) {
            Text(
                text = if (isUser) "YOU" else "J.A.R.V.I.S.",
                style = MaterialTheme.typography.labelSmall,
                color = if (isUser) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
            }
            if (!isUser) {
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy response", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onSpeak, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.VolumeUp, contentDescription = "Speak offline", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share response", modifier = Modifier.size(18.dp))
                    }
                    if (isLastAssistant) {
                        IconButton(onClick = onRegenerate, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Regenerate response", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationHistoryPanel(
    threads: List<ConversationThreadEntity>,
    activeThreadId: String,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectThread: (String) -> Unit,
    onDeleteThread: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Conversations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            GlassButton(onClick = onNewChat, primary = true) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Spacer(Modifier.width(4.dp))
                Text("New", color = Color.White)
            }
        }
        GlassTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = "Search conversations...",
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) }
        )
        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        if (threads.isEmpty()) {
            Text("No saved conversations yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(threads, key = { it.id }) { thread ->
                    val selected = thread.id == activeThreadId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectThread(thread.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = thread.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteThread(thread.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete conversation", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("JARVIS Response", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share JARVIS response"))
}
