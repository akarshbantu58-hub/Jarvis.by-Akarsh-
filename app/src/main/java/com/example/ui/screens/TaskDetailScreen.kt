package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.automation.crossapp.CrossAppStepStatus
import com.example.ui.JarvisViewModel
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill

@Composable
fun TaskDetailScreen(viewModel: JarvisViewModel) {
    val state by viewModel.crossAppState.collectAsStateWithLifecycle()
    val plan = state.activePlan

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Cross-App Task Monitor",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            // Live Compact Progress Panel
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(plan?.title ?: "No Active Workflow", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (state.currentAppLabel.isNotBlank()) "App: ${state.currentAppLabel} • ${state.currentActionLabel}" else state.currentActionLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(label = state.orbState.label, color = MaterialTheme.colorScheme.primary)
                    }

                    val progress = if (state.totalSteps > 0) state.completedSteps.toFloat() / state.totalSteps else 0f
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        "Completed ${state.completedSteps}/${state.totalSteps} • Remaining ${(state.totalSteps - state.completedSteps).coerceAtLeast(0)} • Duration ${state.elapsedMs / 1000}s • Duplicate Guard ${state.executedIdempotencyKeys.size}",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.isRunning) {
                            OutlinedButton(
                                onClick = { if (state.isPaused) viewModel.resumeCrossAppTask() else viewModel.pauseCrossAppTask() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("task_pause_resume_button")
                            ) {
                                Icon(if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = "Pause or resume")
                                Text(if (state.isPaused) "Resume" else "Pause")
                            }
                            LiquidGlassButton(
                                text = "Stop Now",
                                onClick = { viewModel.stopCrossAppTask() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("task_stop_button")
                            )
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.stopCrossAppTask() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Clear status")
                                Text("Reset Monitor")
                            }
                        }
                    }
                }
            }

            // Explicit Send Confirmation Gate
            state.pendingConfirmation?.let { confirm ->
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = "Confirmation required", tint = MaterialTheme.colorScheme.secondary)
                            Text(confirm.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(confirm.summary, style = MaterialTheme.typography.bodySmall)
                        Text("Recipient: ${confirm.recipientLabel} (${confirm.targetApp})", style = MaterialTheme.typography.labelLarge)
                        Text("Caption: ${confirm.payloadPreview}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidGlassButton(
                                text = "Approve & Send",
                                onClick = { viewModel.resolveCrossAppConfirmation(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("task_confirm_approve_button")
                            )
                            OutlinedButton(
                                onClick = { viewModel.resolveCrossAppConfirmation(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("task_confirm_cancel_button")
                            ) {
                                Text("Cancel Send")
                            }
                        }
                    }
                }
            }

            // Step-by-step Verification List
            if (plan != null) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Execution Plan & Verification", style = MaterialTheme.typography.titleMedium)
                        plan.steps.forEachIndexed { idx, step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = when (step.status) {
                                        CrossAppStepStatus.VERIFIED -> Icons.Default.CheckCircle
                                        CrossAppStepStatus.FAILED, CrossAppStepStatus.CANCELLED -> Icons.Default.Cancel
                                        CrossAppStepStatus.AWAITING_CONFIRMATION -> Icons.Default.Warning
                                        else -> Icons.Default.HourglassTop
                                    },
                                    contentDescription = step.status.name,
                                    tint = when (step.status) {
                                        CrossAppStepStatus.VERIFIED -> MaterialTheme.colorScheme.secondary
                                        CrossAppStepStatus.FAILED -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${idx + 1}. ${step.title} [${step.status.name}]", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        step.verificationDetail.ifBlank { step.description },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Logs
            if (state.logs.isNotEmpty()) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Execution Logs", style = MaterialTheme.typography.titleMedium)
                        state.logs.takeLast(20).forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
