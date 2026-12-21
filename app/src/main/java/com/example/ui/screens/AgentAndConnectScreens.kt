package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.agent.AgentApprovalRequest
import com.example.agent.AgentStepStatus
import com.example.agent.AgentTask
import com.example.agent.AgentTaskStatus
import com.example.agent.ReplyTone
import com.example.core.JarvisCoreState
import com.example.integrations.AppCategory
import com.example.integrations.AppIntegrationState
import com.example.integrations.IntegrationStatus
import com.example.notifications.JarvisNotificationListenerService
import com.example.ui.JarvisViewModel
import com.example.ui.components.AnimatedAIOrb
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSettingsPanel
import com.example.ui.components.GlassTextField
import com.example.ui.components.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentDashboardScreen(
    viewModel: JarvisViewModel,
    onOpenHistory: () -> Unit,
    onOpenAppConnect: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tasks by viewModel.agentTasks.collectAsStateWithLifecycle()
    val progress by viewModel.agentProgress.collectAsStateWithLifecycle()
    val approval by viewModel.agentApproval.collectAsStateWithLifecycle()
    val drafts by viewModel.communicationDrafts.collectAsStateWithLifecycle()
    val commSummary by viewModel.lastCommunicationSummary.collectAsStateWithLifecycle()
    val feedbackList by viewModel.agentFeedback.collectAsStateWithLifecycle()

    var instructionInput by remember { mutableStateOf("") }
    var selectedTone by remember { mutableStateOf(ReplyTone.CONCISE) }
    var feedbackTarget by remember { mutableStateOf<AgentTask?>(null) }
    var notifAccessGranted by remember {
        mutableStateOf(JarvisNotificationListenerService.isPermissionGranted(context))
    }

    LaunchedEffect(Unit) {
        notifAccessGranted = JarvisNotificationListenerService.isPermissionGranted(context)
    }

    feedbackTarget?.let { target ->
        FeedbackCorrectionDialog(
            task = target,
            onDismiss = { feedbackTarget = null },
            onSave = { outcome, note, pref ->
                viewModel.saveAgentFeedback(target.taskId, outcome, note, pref)
                feedbackTarget = null
            }
        )
    }

    val orbState = when {
        approval != null -> if (progress.runningCount > 0) JarvisCoreState.EXECUTING else JarvisCoreState.THINKING
        progress.runningCount > 0 -> JarvisCoreState.EXECUTING
        tasks.any { it.status == AgentTaskStatus.FAILED } && tasks.firstOrNull()?.status == AgentTaskStatus.FAILED -> JarvisCoreState.ERROR
        else -> JarvisCoreState.IDLE
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Orb
            item {
                GlassCard(highlightBorder = progress.activeAgentsCount > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AnimatedAIOrb(
                            state = orbState,
                            taskProgress = progress.overallProgress,
                            intensity = settings.animationIntensity,
                            size = 86.dp,
                            showLabel = false
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Autonomous Agent Engine",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "App: ${progress.currentAppControlled} • ${progress.currentStep}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (progress.runningCount > 0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { progress.overallProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenAppConnect,
                            modifier = Modifier.testTag("agent_open_app_connect")
                        ) {
                            Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("App Connect (105)")
                        }
                        OutlinedButton(onClick = onOpenHistory) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("History")
                        }
                    }
                }
            }

            // 4 Live Metric Pills
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AgentMetricCard("Active", progress.activeAgentsCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    AgentMetricCard("Running", progress.runningCount.toString(), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                    AgentMetricCard("Done", progress.completedCount.toString(), Color(0xFF38BDF8), Modifier.weight(1f))
                    AgentMetricCard("Approvals", progress.pendingApprovalCount.toString(), if (progress.pendingApprovalCount > 0) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                }
            }

            // Pending Approval Gate
            approval?.let { req ->
                item {
                    AgentApprovalCard(
                        request = req,
                        onApprove = { draft -> viewModel.submitAgentApproval(true, draft) },
                        onDecline = { viewModel.submitAgentApproval(false) }
                    )
                }
            }

            // Launch / Schedule New Agent Task
            item {
                GlassSettingsPanel(
                    title = "Dispatch Multi-Step Agent",
                    subtitle = "Runs sequentially with Room persistence, error recovery, and explicit approval before sending."
                ) {
                    GlassTextField(
                        value = instructionInput,
                        onValueChange = { instructionInput = it },
                        placeholder = "e.g. Organise my WhatsApp messages & prepare replies",
                        singleLine = false,
                        testTag = "agent_instruction_input"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassButton(
                            onClick = {
                                if (instructionInput.isNotBlank()) {
                                    viewModel.startAgentTask(instructionInput)
                                    instructionInput = ""
                                }
                            },
                            enabled = instructionInput.isNotBlank(),
                            primary = true,
                            testTag = "agent_run_button",
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Now", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        GlassButton(
                            onClick = {
                                if (instructionInput.isNotBlank()) {
                                    viewModel.scheduleBackgroundAgentTask(instructionInput)
                                    instructionInput = ""
                                }
                            },
                            enabled = instructionInput.isNotBlank(),
                            testTag = "agent_schedule_bg_button",
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Queue BG")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Organise WhatsApp messages & prepare replies",
                            "Summarise Gmail inbox drafts",
                            "Compare wireless earbuds in Chrome",
                            "Open Google Maps directions to nearest cafe"
                        ).forEach { prompt ->
                            AssistChip(
                                onClick = { instructionInput = prompt },
                                label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }

            // AI Communication Assistant
            item {
                GlassSettingsPanel(
                    title = "AI Communication Assistant",
                    subtitle = "Reads only opted-in notifications (OTP, PIN & banking skipped). Never sends automatically."
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatusPill(
                            label = if (notifAccessGranted) "Notification Access On" else "Notification Access Off",
                            active = notifAccessGranted
                        )
                        TextButton(onClick = { viewModel.openNotificationListenerSettings(context) }) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (notifAccessGranted) "Manage" else "Enable")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Reply Tone", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReplyTone.entries.forEach { tone ->
                            FilterChip(
                                selected = selectedTone == tone,
                                onClick = { selectedTone = tone },
                                label = { Text(tone.label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassButton(
                        onClick = { viewModel.analyzeNotificationsAndDraftReplies(selectedTone) },
                        testTag = "agent_summarize_notifications_btn",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Summarize Notifications & Draft Replies")
                    }
                    AnimatedVisibility(visible = !commSummary.isNullOrBlank()) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Text("Summary", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(commSummary.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (drafts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        drafts.forEach { d ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${d.sourceApp} • ${d.sender}", style = MaterialTheme.typography.labelLarge)
                                        Text(d.tone.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(d.suggestedReply, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Task list header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Persistent Agent Tasks (${tasks.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (feedbackList.isNotEmpty()) {
                        Text(
                            text = "${feedbackList.size} learned notes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (tasks.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            text = "No autonomous agent tasks yet. Dispatch a task above or pick a quick workflow template.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(tasks, key = { it.taskId }) { task ->
                    AgentTaskItemCard(
                        task = task,
                        onPause = { viewModel.pauseAgentTask(task.taskId) },
                        onResume = { viewModel.resumeAgentTask(task.taskId) },
                        onStop = { viewModel.stopAgentTask(task.taskId) },
                        onFeedback = { feedbackTarget = task }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun AgentMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(text = value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun AgentApprovalCard(
    request: AgentApprovalRequest,
    onApprove: (String?) -> Unit,
    onDecline: () -> Unit
) {
    var draftText by remember(request) { mutableStateOf(request.draftText.orEmpty()) }
    GlassCard(highlightBorder = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFF59E0B))
            Spacer(modifier = Modifier.width(8.dp))
            Text(request.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(request.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (request.draftText != null) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = "Edit draft before preparing...",
                singleLine = false,
                testTag = "agent_approval_draft_input"
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(
                onClick = { onApprove(draftText.takeIf { it.isNotBlank() }) },
                primary = true,
                testTag = "agent_approve_button",
                modifier = Modifier.weight(1f)
            ) {
                Text(request.actionLabel, color = Color.White)
            }
            GlassButton(
                onClick = onDecline,
                testTag = "agent_decline_button",
                modifier = Modifier.weight(0.7f)
            ) {
                Text("Decline")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgentTaskItemCard(
    task: AgentTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onFeedback: () -> Unit
) {
    var expanded by remember(task.taskId) {
        mutableStateOf(task.status == AgentTaskStatus.RUNNING || task.status == AgentTaskStatus.WAITING_FOR_APPROVAL)
    }
    val statusActive = task.status == AgentTaskStatus.COMPLETED || task.status == AgentTaskStatus.RUNNING || task.status == AgentTaskStatus.QUEUED

    GlassCard(
        highlightBorder = task.status == AgentTaskStatus.RUNNING || task.status == AgentTaskStatus.WAITING_FOR_APPROVAL,
        onClick = { expanded = !expanded }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${task.targetApp} • ${task.integrationMethod}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(label = task.status.name.replace('_', ' '), active = statusActive)
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { task.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Step ${task.currentStepIndex + 1}/${task.steps.size.coerceAtLeast(1)}: ${task.currentStepLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        task.errorInfo?.takeIf { it.isNotBlank() }?.let { err ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                task.steps.forEach { step ->
                    val iconColor = when (step.status) {
                        AgentStepStatus.COMPLETED -> Color(0xFF34D399)
                        AgentStepStatus.FAILED -> MaterialTheme.colorScheme.error
                        AgentStepStatus.RUNNING -> MaterialTheme.colorScheme.primary
                        AgentStepStatus.WAITING_APPROVAL -> Color(0xFFF59E0B)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = if (step.status == AgentStepStatus.FAILED) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(16.dp).padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("${step.stepIndex + 1}. ${step.title}", style = MaterialTheme.typography.bodySmall)
                            if (step.resultNote.isNotBlank()) {
                                Text(
                                    step.resultNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (task.status == AgentTaskStatus.RUNNING || task.status == AgentTaskStatus.PLANNING) {
                OutlinedButton(onClick = onPause) {
                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pause")
                }
            }
            if (task.status == AgentTaskStatus.PAUSED || task.status == AgentTaskStatus.QUEUED || task.status == AgentTaskStatus.FAILED) {
                OutlinedButton(onClick = onResume) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Resume")
                }
            }
            if (task.status != AgentTaskStatus.COMPLETED) {
                OutlinedButton(onClick = onStop) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop")
                }
            }
            OutlinedButton(onClick = onFeedback) {
                Icon(Icons.Default.Feedback, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Feedback")
            }
        }
    }
}

@Composable
private fun FeedbackCorrectionDialog(
    task: AgentTask,
    onDismiss: () -> Unit,
    onSave: (outcome: String, note: String, pref: String?) -> Unit
) {
    var outcome by remember { mutableStateOf("Good") }
    var note by remember { mutableStateOf("") }
    var preference by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Task Feedback & Learning") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Task: ${task.description}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Good", "Needs Fix").forEach { opt ->
                        FilterChip(
                            selected = outcome == opt,
                            onClick = { outcome = opt },
                            label = { Text(opt) }
                        )
                    }
                }
                GlassTextField(value = note, onValueChange = { note = it }, placeholder = "Correction or note...", singleLine = false)
                GlassTextField(value = preference, onValueChange = { preference = it }, placeholder = "Optional preference to remember", singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(outcome, note, preference.takeIf { it.isNotBlank() }) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisAppConnectScreen(
    viewModel: JarvisViewModel,
    onOpenOAuth: () -> Unit = {}
) {
    val context = LocalContext.current
    val integrations by viewModel.appIntegrations.collectAsStateWithLifecycle()
    val oauthViews by viewModel.oauthConnections.collectAsStateWithLifecycle()
    val activeOAuthProviderId by viewModel.oauthActiveProviderId.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AppCategory?>(null) }
    var inspectingItem by remember { mutableStateOf<AppIntegrationState?>(null) }
    var connectingOAuthProviderId by remember { mutableStateOf<String?>(null) }
    var connectingLocalApp by remember { mutableStateOf<AppIntegrationState?>(null) }
    var confirmMasterDisconnect by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (integrations.isEmpty()) viewModel.refreshAppIntegrations()
        viewModel.refreshOAuthAccounts()
    }

    fun triggerConnectPanel(item: AppIntegrationState) {
        inspectingItem = null
        val matched = viewModel.findOAuthProviderForApp(
            appId = item.profile.id,
            packageName = item.profile.packageName,
            appName = item.profile.appName
        )
        if (matched != null && matched.supportsOAuth) {
            connectingOAuthProviderId = matched.providerId
        } else {
            connectingLocalApp = item
        }
    }

    val filtered = remember(integrations, searchQuery, selectedCategory) {
        integrations.filter { state ->
            val matchCat = selectedCategory == null || state.profile.category == selectedCategory
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                state.profile.appName.lowercase().contains(q) ||
                state.profile.packageName.lowercase().contains(q) ||
                state.profile.category.displayName.lowercase().contains(q)
            matchCat && matchQuery
        }
    }

    val installedCount = integrations.count { it.isInstalled }
    val connectedCount = integrations.count { it.isConnected }
    val financeCount = integrations.count { it.profile.isFinanceRestricted }

    if (confirmMasterDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmMasterDisconnect = false },
            title = { Text("Master Disconnect All?") },
            text = { Text("Removes all saved OAuth/connection metadata across every integrated app. Passwords are never stored by JARVIS.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.masterDisconnectIntegrations()
                    viewModel.disconnectAllOAuthAccounts()
                    confirmMasterDisconnect = false
                }) { Text("Disconnect All", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmMasterDisconnect = false }) { Text("Cancel") }
            }
        )
    }

    connectingOAuthProviderId?.let { pid ->
        val freshView = oauthViews.firstOrNull { it.config.providerId == pid }
        if (freshView != null) {
            ChatGptStyleOAuthPanel(
                view = freshView,
                isConnecting = activeOAuthProviderId == pid,
                initialClientId = viewModel.getStoredPublicClientId(pid),
                initialBackendUrl = viewModel.getStoredBackendExchangeUrl(),
                hasBackendConfigured = viewModel.hasBackendExchangeConfigured(),
                onDismiss = { connectingOAuthProviderId = null },
                onStartOAuth = { viewModel.startOAuthConnection(pid) },
                onSaveConfigAndStartOAuth = { clientId, backendUrl ->
                    viewModel.savePublicOAuthConfigAndConnect(pid, clientId, backendUrl)
                },
                onCancelOAuth = { viewModel.cancelOAuthConnection(pid) },
                onRefreshToken = { viewModel.refreshOAuthToken(pid) },
                onValidate = { viewModel.validateOAuthConnection(pid) },
                onDisconnect = { viewModel.disconnectOAuthAccount(pid) },
                onOpenDocs = {
                    runCatching {
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(freshView.config.documentationUrl)
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                }
            )
        }
    }

    connectingLocalApp?.let { localItem ->
        val freshLocal = integrations.firstOrNull { it.profile.id == localItem.profile.id } ?: localItem
        LocalAppConnectionPanel(
            state = freshLocal,
            onDismiss = { connectingLocalApp = null },
            onConnectLocal = { viewModel.connectIntegration(freshLocal.profile.id) },
            onDisconnectLocal = { viewModel.disconnectIntegration(freshLocal.profile.id) },
            onOpenApp = { viewModel.launchPackage(freshLocal.profile.packageName) },
            onOpenNotifSettings = { viewModel.openNotificationListenerSettings(context) }
        )
    }

    inspectingItem?.let { item ->
        val freshItem = integrations.firstOrNull { it.profile.id == item.profile.id } ?: item
        AppIntegrationDetailSheet(
            state = freshItem,
            onDismiss = { inspectingItem = null },
            onConnect = { triggerConnectPanel(freshItem) },
            onDisconnect = { viewModel.disconnectIntegration(freshItem.profile.id) },
            onCheckHealth = { viewModel.checkIntegrationHealth(freshItem.profile.id) },
            onLaunch = { viewModel.launchPackage(freshItem.profile.packageName) },
            onOpenNotifSettings = { viewModel.openNotificationListenerSettings(context) }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("JARVIS APP CONNECT", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${integrations.size} apps across ${AppCategory.entries.size} categories • Honest capability reporting",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.refreshAppIntegrations() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh app catalog")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AgentMetricCard("Catalog", integrations.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        AgentMetricCard("Installed", installedCount.toString(), Color(0xFF38BDF8), Modifier.weight(1f))
                        AgentMetricCard("Connected", connectedCount.toString(), Color(0xFF34D399), Modifier.weight(1f))
                        AgentMetricCard("Protected", financeCount.toString(), Color(0xFFF59E0B), Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenOAuth,
                            modifier = Modifier.testTag("app_connect_open_oauth_btn")
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("OAuth 2.0 Accounts")
                        }
                        if (connectedCount > 0) {
                            OutlinedButton(onClick = { confirmMasterDisconnect = true }) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Master Disconnect All")
                            }
                        }
                    }
                }
            }

            item {
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search 105 apps (WhatsApp, Gmail, Spotify, Uber...)",
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    testTag = "app_connect_search_input"
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${integrations.size})") }
                    )
                    AppCategory.entries.forEach { cat ->
                        val count = integrations.count { it.profile.category == cat }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text("${cat.displayName} ($count)") }
                        )
                    }
                }
            }

            items(filtered, key = { it.profile.id }) { item ->
                val linkedOAuth = remember(item.profile.id, oauthViews) {
                    viewModel.findOAuthProviderForApp(item.profile.id, item.profile.packageName, item.profile.appName)
                        ?.takeIf { it.supportsOAuth }
                }
                val isOAuthConnected = linkedOAuth?.let { p ->
                    oauthViews.firstOrNull { it.config.providerId == p.providerId }?.record?.status ==
                        com.example.oauth.OAuthConnectionStatus.CONNECTED
                } ?: false
                val effectiveConnected = item.isConnected || isOAuthConnected
                GlassCard(
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(14.dp),
                    highlightBorder = isOAuthConnected,
                    onClick = { inspectingItem = item }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.profile.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (item.profile.isFinanceRestricted) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(Icons.Default.Security, contentDescription = "Finance protected", tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                if (linkedOAuth != null) "${item.profile.category.displayName} • OAuth 2.0"
                                else "${item.profile.category.displayName} • ${item.profile.primaryMethod.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (linkedOAuth != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                when {
                                    isOAuthConnected -> "OAuth account connected"
                                    item.isInstalled -> "Installed on device"
                                    else -> "Not detected • ${item.profile.packageName}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOAuthConnected || item.isInstalled) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (item.profile.isFinanceRestricted) {
                            StatusPill(label = "Protected", active = false)
                        } else {
                            OutlinedButton(
                                onClick = { triggerConnectPanel(item) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("app_row_connect_btn_${item.profile.id}")
                            ) {
                                Text(
                                    text = if (effectiveConnected) "Connected" else "Connect",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (effectiveConnected) Color(0xFF34D399) else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppIntegrationDetailSheet(
    state: AppIntegrationState,
    onDismiss: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onCheckHealth: () -> Unit,
    onLaunch: () -> Unit,
    onOpenNotifSettings: () -> Unit
) {
    val profile = state.profile
    GlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.appName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(profile.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    label = state.status.label,
                    active = state.status == IntegrationStatus.CONNECTED || state.status == IntegrationStatus.AVAILABLE
                )
            }

            Text("Health: ${state.healthSummary}", style = MaterialTheme.typography.bodyMedium)

            if (profile.isFinanceRestricted) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFF59E0B))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Finance Protection Active: JARVIS never performs payments, transfers, OTP reads, or banking automation.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Text("Supported Methods", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                profile.supportedMethods.forEach { method ->
                    AssistChip(onClick = {}, label = { Text(method.label) })
                }
            }

            Text("Available Actions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            profile.availableActions.forEach { action ->
                Text("• $action", style = MaterialTheme.typography.bodyMedium)
            }

            Text("Known Limitations", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(profile.knownLimitations, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (state.missingPermissions.isNotEmpty()) {
                Text("Missing Permissions: ${state.missingPermissions.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (state.missingPermissions.any { it.contains("Notification", ignoreCase = true) }) {
                    OutlinedButton(onClick = onOpenNotifSettings) { Text("Open Notification Access Settings") }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!profile.isFinanceRestricted) {
                    GlassButton(
                        onClick = { if (state.isConnected) onDisconnect() else onConnect() },
                        primary = !state.isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (state.isConnected) "Disconnect" else "Connect",
                            color = if (!state.isConnected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                GlassButton(onClick = onCheckHealth, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Check Health")
                }
            }
            if (state.isInstalled) {
                OutlinedButton(onClick = onLaunch, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open ${profile.appName}")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
