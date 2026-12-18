package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.automation.StepStatus
import com.example.automation.TaskState
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.StatusPill

@Composable
fun TaskDashboardScreen(
    viewModel: JarvisViewModel,
    onOpenHistory: () -> Unit
) {
    val queuedTasks by viewModel.queuedTasks.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    var customPlanInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Autonomous Task Engine", style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(onClick = onOpenHistory) { Text("History") }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customPlanInput,
                    onValueChange = { customPlanInput = it },
                    placeholder = { Text("Compound command: open WhatsApp... then open Instagram...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("task_command_input")
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (customPlanInput.isNotBlank()) {
                            viewModel.sendCommand(customPlanInput, speakReply = false)
                            customPlanInput = ""
                        }
                    },
                    modifier = Modifier.testTag("task_execute_button")
                ) {
                    Text("Execute")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Explicit Confirmation Gate Card
            pendingConfirmation?.let { req ->
                JarvisGlassCard(highlightBorder = true) {
                    Text("APPROVAL REQUIRED", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(req.title, style = MaterialTheme.typography.titleMedium)
                    Text(req.previewMessage, style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (req.candidates.isNotEmpty()) {
                        req.candidates.forEach { candidate ->
                            OutlinedButton(
                                onClick = { viewModel.submitConfirmation(true, candidate) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Text("Select: $candidate")
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { viewModel.submitConfirmation(false) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { viewModel.submitConfirmation(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("confirm_approve_button")
                            ) {
                                Text(req.actionLabel)
                            }
                            OutlinedButton(
                                onClick = { viewModel.submitConfirmation(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("confirm_decline_button")
                            ) {
                                Text("Decline")
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (queuedTasks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.pauseTasks() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause")
                        Spacer(Modifier.width(4.dp))
                        Text("Pause")
                    }
                    OutlinedButton(
                        onClick = { viewModel.resumeTasks() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume")
                        Spacer(Modifier.width(4.dp))
                        Text("Resume")
                    }
                    Button(
                        onClick = { viewModel.cancelTasks() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = "Cancel")
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (queuedTasks.isEmpty()) {
                    item {
                        JarvisGlassCard {
                            Text("No Active Task Queue", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Try a compound instruction like:\n\"Open WhatsApp and prepare a message to Tarun saying I will come tomorrow, then open Instagram and search for @example\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(queuedTasks, key = { it.taskId }) { task ->
                    JarvisGlassCard(highlightBorder = task.status == TaskState.RUNNING || task.status == TaskState.WAITING_FOR_CONFIRMATION) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${task.targetApp} • ${task.taskId}", style = MaterialTheme.typography.labelLarge)
                            StatusPill(
                                label = task.status.name,
                                active = task.status == TaskState.COMPLETED || task.status == TaskState.RUNNING
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(task.instruction, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { task.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Real Progress: ${(task.progressFraction * 100).toInt()}% • Verification: ${task.verificationResult}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!task.errorDetails.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Error: ${task.errorDetails}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        task.steps.forEach { step ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 3.dp)
                            ) {
                                val icon = when (step.status) {
                                    StepStatus.COMPLETED -> Icons.Default.CheckCircle
                                    StepStatus.FAILED -> Icons.Default.ErrorOutline
                                    else -> Icons.Default.RadioButtonUnchecked
                                }
                                val tint = when (step.status) {
                                    StepStatus.COMPLETED -> MaterialTheme.colorScheme.tertiary
                                    StepStatus.FAILED -> MaterialTheme.colorScheme.error
                                    StepStatus.RUNNING -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Icon(icon, contentDescription = step.status.name, tint = tint)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(step.title, style = MaterialTheme.typography.bodyMedium)
                                    if (step.detail.isNotBlank()) {
                                        Text(
                                            step.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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

@Composable
fun TaskHistoryScreen(viewModel: JarvisViewModel) {
    val history by viewModel.taskHistory.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Task Execution History", style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(onClick = { viewModel.clearHistory() }) { Text("Clear") }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (history.isEmpty()) {
                    item {
                        JarvisGlassCard {
                            Text("No recorded task executions yet.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                items(history, key = { it.taskId }) { item ->
                    JarvisGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${item.targetApp} • ${item.taskId}", style = MaterialTheme.typography.labelLarge)
                            StatusPill(label = item.status, active = item.status == "COMPLETED")
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(item.instruction, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            item.stepsSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!item.errorDetails.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.errorDetails, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppsIntegrationScreen(viewModel: JarvisViewModel) {
    val integrations = remember { viewModel.allAppIntegrations() }
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }

    val filtered = remember(installedApps, search) {
        if (search.isBlank()) installedApps
        else installedApps.filter {
            it.appName.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
            Text("Application Integrations", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search installed applications...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text("Supported Autonomous Modules", style = MaterialTheme.typography.titleMedium)
                }
                items(integrations, key = { it.id }) { spec ->
                    JarvisGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spec.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    spec.supportedActions.joinToString(" • "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (spec.packageName != "local.notes") {
                                OutlinedButton(onClick = { viewModel.launchPackage(spec.packageName) }) {
                                    Icon(Icons.Default.Launch, contentDescription = "Launch ${spec.displayName}")
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open")
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("All Launchable Apps (${filtered.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(filtered, key = { it.packageName }) { app ->
                    JarvisGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.titleMedium)
                                Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(onClick = { viewModel.launchPackage(app.packageName) }) {
                                Text("Launch")
                            }
                        }
                    }
                }
            }
        }
    }
}
