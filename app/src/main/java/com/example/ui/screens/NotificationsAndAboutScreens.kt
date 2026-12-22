package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.PermissionKind
import com.example.ui.JarvisViewModel
import com.example.ui.components.GradientIcon
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldMatrix
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisPrimaryOrange
import com.example.ui.theme.JarvisPrimaryRed

/**
 * Live notifications & assistant activity center showing real wake/overlay states,
 * active tasks, pending reminders, pending approvals, and recent execution alerts.
 */
@Composable
fun NotificationsScreen(
    viewModel: JarvisViewModel,
    onOpenTasks: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val overlayActive by viewModel.overlayActive.collectAsStateWithLifecycle()
    val activeTask by viewModel.activeTask.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val agentApproval by viewModel.agentApproval.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val history by viewModel.taskHistory.collectAsStateWithLifecycle()
    val diagnostics by viewModel.aiDiagnostics.collectAsStateWithLifecycle()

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
                text = "Notifications & Alerts",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )

            // Live Service Statuses
            LiquidGlassCard(highlightBorder = wakeRunning || overlayActive) {
                Text("Active Assistant Services", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wake-Word Foreground Service", style = MaterialTheme.typography.bodyMedium)
                    StatusPill(label = if (wakeRunning) "ACTIVE" else "STOPPED", active = wakeRunning)
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Floating Capsule Overlay", style = MaterialTheme.typography.bodyMedium)
                    StatusPill(label = if (overlayActive) "VISIBLE" else "HIDDEN", active = overlayActive)
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI Connector Health", style = MaterialTheme.typography.bodyMedium)
                    StatusPill(label = diagnostics.status.label.uppercase(), active = diagnostics.isHealthy)
                }
            }

            // Pending Approvals
            if (pendingConfirmation != null || agentApproval != null) {
                LiquidGlassCard(
                    highlightBorder = true,
                    onClick = onOpenTasks,
                    modifier = Modifier.testTag("notifications_pending_approval_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GradientIcon(icon = Icons.Rounded.Security, contentDescription = "Approval needed")
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Action Approval Waiting", style = MaterialTheme.typography.titleMedium, color = JarvisAmber)
                            Text(
                                text = pendingConfirmation?.previewMessage ?: agentApproval?.summary ?: "Review requested action.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Active Automation
            activeTask?.let { task ->
                LiquidGlassCard(highlightBorder = true, onClick = onOpenTasks) {
                    Text("Running Task • ${task.targetApp}", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(task.currentStepTitle, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Pending Reminders
            val openReminders = reminders.filter { !it.isCompleted }
            LiquidGlassCard {
                Text("Reminders (${openReminders.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (openReminders.isEmpty()) {
                    Text(
                        text = "No pending reminders right now.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    openReminders.take(5).forEach { rem ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = JarvisPrimaryOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = rem.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Recent Task Alerts
            LiquidGlassCard(onClick = onOpenHistory) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Task Alerts", style = MaterialTheme.typography.titleMedium)
                    Text("View All", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(8.dp))
                if (history.isEmpty()) {
                    Text(
                        text = "Task completions and error alerts will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    history.take(4).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (item.status.equals("COMPLETED", ignoreCase = true) ||
                                    item.status.equals("SUCCESS", ignoreCase = true)
                                ) EmeraldMatrix else JarvisPrimaryRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = item.instruction,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = item.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            LiquidGlassButton(
                onClick = onOpenPermissions,
                modifier = Modifier.fillMaxWidth(),
                testTag = "notifications_open_permissions_button"
            ) {
                Text("Manage Notification & Overlay Permissions")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * Brand identity, version info, Google Play readiness & Data Safety disclosures,
 * permission disclosures, and quick account disconnect/data-deletion controls.
 */
@Composable
fun AboutJarvisScreen(
    viewModel: JarvisViewModel,
    onOpenOAuth: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val context = LocalContext.current
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val oauthMetrics by viewModel.oauthMetrics.collectAsStateWithLifecycle()

    val accGranted = permissions.firstOrNull { it.kind == PermissionKind.ACCESSIBILITY }?.isGranted == true
    val micGranted = permissions.firstOrNull { it.kind == PermissionKind.MICROPHONE }?.isGranted == true
    val overlayGranted = permissions.firstOrNull { it.kind == PermissionKind.OVERLAY }?.isGranted == true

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
            LiquidGlassCard(highlightBorder = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    GradientIcon(
                        icon = Icons.Rounded.Info,
                        contentDescription = "JARVIS AI",
                        size = 52.dp,
                        iconSize = 26.dp
                    )
                    Column {
                        Text(
                            text = "JARVIS AI",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Native Kotlin & Jetpack Compose",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Device: ${telemetry.manufacturer} ${telemetry.model} • Android ${telemetry.androidVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisPrimaryOrange
                        )
                    }
                }
            }

            // Explicit Permission Disclosures (Google Play requirement)
            LiquidGlassCard {
                Text("Permission & Privacy Disclosures", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                DisclosureRow(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone (RECORD_AUDIO)",
                    status = if (micGranted) "Granted" else "Off",
                    description = "Used only for voice commands and optional hands-free wake-word detection. Audio is never saved permanently."
                )
                Spacer(Modifier.height(10.dp))
                DisclosureRow(
                    icon = Icons.Rounded.VerifiedUser,
                    title = "Accessibility Service",
                    status = if (accGranted) "Enabled" else "Off",
                    description = "Used only when you explicitly run automation tasks or ask JARVIS to read the current screen. No passwords or sensitive fields are collected."
                )
                Spacer(Modifier.height(10.dp))
                DisclosureRow(
                    icon = Icons.Rounded.Security,
                    title = "Display Over Other Apps",
                    status = if (overlayGranted) "Granted" else "Off",
                    description = "Shows the compact floating \"Ask JARVIS\" capsule over other apps when enabled."
                )
                Spacer(Modifier.height(10.dp))
                LiquidGlassButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Review System Permissions")
                }
            }

            // Google Play Release & Data Safety Readiness Checklist
            LiquidGlassCard {
                Text("Play Store Readiness & Data Safety", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Engineering checklist before uploading to Google Play Console (release approval is determined solely by Google Play review).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                ReadinessItem("Target SDK 36 & ARM64 native architecture configured")
                ReadinessItem("R8 / ProGuard keep rules configured for release shrinking")
                ReadinessItem("No broad storage permissions; Photo Picker used for media")
                ReadinessItem("Encrypted local OAuth tokens via Android Keystore")
                ReadinessItem("In-app personal data deletion & account disconnect available")
                ReadinessItem("Before publishing: host your public Privacy Policy HTTPS URL and complete the Play Console Data Safety & Accessibility Declaration forms")
            }

            // Data Management & Account Controls
            LiquidGlassCard {
                Text("Account & Data Controls", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${oauthMetrics.totalConnectedAccounts} connected OAuth account(s). You can disconnect accounts or wipe local JARVIS memories and chat history at any time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassButton(
                        onClick = onOpenOAuth,
                        modifier = Modifier.weight(1f),
                        testTag = "about_manage_oauth_button"
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Accounts")
                    }
                    LiquidGlassButton(
                        onClick = { viewModel.clearAllPersonalData() },
                        primary = true,
                        modifier = Modifier.weight(1f),
                        testTag = "about_delete_data_button"
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Data", color = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DisclosureRow(
    icon: ImageVector,
    title: String,
    status: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = JarvisPrimaryOrange,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (status == "Granted" || status == "Enabled") EmeraldMatrix else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReadinessItem(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = JarvisPrimaryRed,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
