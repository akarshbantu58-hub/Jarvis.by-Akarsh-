package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.ai.SupportedGeminiModels
import com.example.cloud.CloudPublishDraft
import com.example.cloud.CompatibilityState
import com.example.cloud.FeatureFlags
import com.example.cloud.GoogleSignInCard
import com.example.cloud.NativeUpdateStatus
import com.example.cloud.RemoteThemeConfig
import com.example.cloud.findActivity
import com.example.ui.JarvisViewModel
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudControlCenterScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val cloudState by viewModel.cloudUpdateState.collectAsStateWithLifecycle()
    val playUpdate by viewModel.playUpdateState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.startCloudSync()
    }

    var draftModel by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.aiModel)
    }
    var draftPrompt by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.systemPrompt)
    }
    var draftTemp by remember(cloudState.activeConfig.versionNumber) {
        mutableDoubleStateOf(cloudState.activeConfig.temperature)
    }
    var draftMinVer by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.minAppVersionCode.toString())
    }
    var draftPrimaryHex by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.primaryHex)
    }
    var draftOrangeHex by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.orangeHex)
    }
    var draftPreset by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.themePreset)
    }
    var draftNotes by remember { mutableStateOf("") }
    var flagCrossApp by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.enableCrossAppAutomation)
    }
    var flagStudio by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.enableCreativeStudio)
    }
    var flagEleven by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.enableElevenLabsVoice)
    }
    var flagStreaming by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.enableStreamingChat)
    }
    var flagOverlay by remember(cloudState.activeConfig.versionNumber) {
        mutableStateOf(cloudState.activeConfig.enableOverlayAssistant)
    }

    val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }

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
                text = "Cloud Update Control Center",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "One-install online config sync via Firebase Firestore, Remote Config, App Check, and Google Play In-App Updates. No arbitrary code execution or external APK downloads.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. Google Sign-In Gate (Credential Manager)
            GoogleSignInCard(
                userState = cloudState.currentUser,
                isBusy = cloudState.isSyncing,
                statusText = cloudState.lastSyncStatus,
                onSignInClick = { viewModel.signInCloudWithGoogle(context) },
                onSignOutClick = { viewModel.signOutCloud() }
            )

            // 2. Sync & Compatibility Diagnostics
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = "Cloud sync diagnostics")
                            Text("Sync Diagnostics", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill(
                            label = when (cloudState.compatibilityState) {
                                CompatibilityState.COMPATIBLE -> "Compatible"
                                CompatibilityState.UPDATE_REQUIRED -> "Update Required"
                                CompatibilityState.FALLBACK_LOCAL -> "Local Defaults"
                            },
                            color = when (cloudState.compatibilityState) {
                                CompatibilityState.COMPATIBLE -> MaterialTheme.colorScheme.secondary
                                CompatibilityState.UPDATE_REQUIRED -> MaterialTheme.colorScheme.error
                                CompatibilityState.FALLBACK_LOCAL -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Text("App Version: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall)
                    Text("Active Config: v${cloudState.activeConfig.versionNumber} • minCode ${cloudState.activeConfig.minAppVersionCode} • ${cloudState.activeConfig.status}", style = MaterialTheme.typography.bodySmall)
                    Text("Remote Config: ${if (cloudState.isRemoteConfigActive) "Activated" else "Pending"} • Firestore Stream: ${if (cloudState.isFirestoreListenerActive) "Live" else "Inactive"}", style = MaterialTheme.typography.bodySmall)
                    Text("AI Model: ${cloudState.activeConfig.aiModel} • Theme: ${cloudState.activeConfig.themePreset}", style = MaterialTheme.typography.bodySmall)
                    if (cloudState.lastSyncTimestampMs > 0L) {
                        Text(
                            "Last Synced: ${timeFmt.format(Date(cloudState.lastSyncTimestampMs))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    cloudState.lastError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedButton(
                        onClick = { viewModel.refreshRemoteConfig() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("cloud_refresh_remote_config_button")
                    ) {
                        Text("Fetch Remote Config Now")
                    }
                }
            }

            // 3. Google Play In-App Updates (Native Signed Releases)
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = "Google Play updates")
                        Text("Native Updates (Google Play)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(playUpdate.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.checkPlayNativeUpdate() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cloud_check_play_update_button")
                        ) {
                            Text("Check Play Updates")
                        }
                        if (playUpdate.status == NativeUpdateStatus.UPDATE_AVAILABLE) {
                            LiquidGlassButton(
                                text = "Update Now",
                                onClick = {
                                    context.findActivity()?.let { act ->
                                        viewModel.launchPlayNativeUpdate(act)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cloud_start_play_update_button")
                            )
                        }
                    }
                }
            }

            // 4. Developer-Only Publishing Dashboard
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (cloudState.currentUser?.isAdmin == true) Icons.Default.Publish else Icons.Default.Lock,
                            contentDescription = "Admin publishing status"
                        )
                        Text("Developer Publishing Dashboard", style = MaterialTheme.typography.titleMedium)
                    }

                    if (cloudState.currentUser?.isAdmin != true) {
                        Text(
                            "Locked. Only the verified administrator account can publish global configurations, view release audit history, or roll back releases.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("AI Model Preset", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SupportedGeminiModels.catalog.forEach { model ->
                                AssistChip(
                                    onClick = { draftModel = model.id },
                                    label = { Text(if (draftModel == model.id) "✓ ${model.displayName}" else model.displayName) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = draftPrompt,
                            onValueChange = { draftPrompt = it },
                            label = { Text("Centralized System Prompt") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Temperature: ${"%.2f".format(draftTemp)}", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = draftTemp.toFloat(),
                            onValueChange = { draftTemp = it.toDouble() },
                            valueRange = 0f..1.5f
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draftMinVer,
                                onValueChange = { draftMinVer = it.filter(Char::isDigit) },
                                label = { Text("Min VersionCode") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draftPreset,
                                onValueChange = { draftPreset = it },
                                label = { Text("Theme Preset") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draftPrimaryHex,
                                onValueChange = { draftPrimaryHex = it },
                                label = { Text("Primary Hex") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draftOrangeHex,
                                onValueChange = { draftOrangeHex = it },
                                label = { Text("Orange Hex") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        FlagSwitchRow("Cross-App Automation", flagCrossApp) { flagCrossApp = it }
                        FlagSwitchRow("Creative Studio", flagStudio) { flagStudio = it }
                        FlagSwitchRow("ElevenLabs Voice", flagEleven) { flagEleven = it }
                        FlagSwitchRow("Streaming Chat", flagStreaming) { flagStreaming = it }
                        FlagSwitchRow("Floating Overlay Assistant", flagOverlay) { flagOverlay = it }
                        OutlinedTextField(
                            value = draftNotes,
                            onValueChange = { draftNotes = it },
                            label = { Text("Release Notes") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LiquidGlassButton(
                            text = "Publish Update to All Devices",
                            onClick = {
                                viewModel.publishCloudConfig(
                                    CloudPublishDraft(
                                        aiModel = draftModel,
                                        systemPrompt = draftPrompt,
                                        temperature = draftTemp,
                                        minAppVersionCode = draftMinVer.toLongOrNull() ?: 1L,
                                        featureFlags = FeatureFlags(
                                            enableCrossAppAutomation = flagCrossApp,
                                            enableCreativeStudio = flagStudio,
                                            enableElevenLabsVoice = flagEleven,
                                            enableStreamingChat = flagStreaming,
                                            enableOverlayAssistant = flagOverlay
                                        ),
                                        themeConfig = RemoteThemeConfig(
                                            themePreset = draftPreset,
                                            primaryHex = draftPrimaryHex,
                                            orangeHex = draftOrangeHex
                                        ),
                                        notes = draftNotes
                                    )
                                )
                                draftNotes = ""
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("cloud_publish_config_button")
                        )
                    }
                }
            }

            // 5. Release History & One-Tap Rollback (Admin only)
            if (cloudState.currentUser?.isAdmin == true) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Release history")
                            Text("Release History & Rollback", style = MaterialTheme.typography.titleMedium)
                        }
                        if (cloudState.releaseHistory.isEmpty()) {
                            Text("No published releases recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            cloudState.releaseHistory.forEach { release ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("v${release.versionNumber} (${release.action}) • ${release.aiModel}", style = MaterialTheme.typography.labelLarge)
                                        Text(release.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.rollbackCloudConfig(release) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = "Rollback to v${release.versionNumber}")
                                        Spacer(modifier = Modifier.widthIn(min = 4.dp))
                                        Text("Restore")
                                    }
                                }
                            }
                        }
                    }
                }

                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Rollout Device Diagnostics (${cloudState.deviceDiagnostics.size})", style = MaterialTheme.typography.titleMedium)
                        if (cloudState.deviceDiagnostics.isEmpty()) {
                            Text("No devices have reported sync telemetry yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            cloudState.deviceDiagnostics.forEach { dev ->
                                Text(
                                    "${dev.deviceModel} (Android ${dev.androidVersion}) • app ${dev.appVersionCode} • cfg v${dev.appliedConfigVersion} • ${dev.compatibilityStatus}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FlagSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
