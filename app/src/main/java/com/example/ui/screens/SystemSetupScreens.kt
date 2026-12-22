package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PermissionKind
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.StatusPill

@Composable
fun PermissionsScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val statuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndTelemetry()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndTelemetry()
    }

    val assistantRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsAndTelemetry()
    }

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
                Text("Permissions & Capabilities", style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(onClick = { viewModel.refreshPermissionsAndTelemetry() }) {
                    Text("Refresh")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Permissions are requested only when you activate each feature. Android restricts background microphone capture unless an explicit foreground service notification is active.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(statuses, key = { it.kind.name }) { item ->
                    JarvisGlassCard(highlightBorder = item.isGranted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title + if (item.isOptional) " (Optional)" else "",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = if (item.isGranted) "GRANTED" else "NOT ENABLED",
                                active = item.isGranted
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(item.purpose, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Disable path: ${item.disableInstructions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    when (item.kind) {
                                        PermissionKind.MICROPHONE -> runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        PermissionKind.NOTIFICATIONS -> {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                runtimePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                viewModel.openAppDetailsSettings(context)
                                            }
                                        }
                                        PermissionKind.OVERLAY -> viewModel.openOverlaySettings(context)
                                        PermissionKind.ACCESSIBILITY -> viewModel.openAccessibilitySettings(context)
                                        PermissionKind.DEFAULT_ASSISTANT -> {
                                            val roleIntent = viewModel.getDefaultAssistantRoleIntent()
                                            if (roleIntent != null) {
                                                assistantRoleLauncher.launch(roleIntent)
                                            } else {
                                                viewModel.openDefaultAssistantSettings(context)
                                            }
                                        }
                                        PermissionKind.LOCATION -> runtimePermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        PermissionKind.CAMERA -> runtimePermLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier.testTag("perm_enable_${item.kind.name.lowercase()}")
                            ) {
                                Text(if (item.isGranted) "Open Settings" else "Enable")
                            }
                            OutlinedButton(onClick = { viewModel.openAppDetailsSettings(context) }) {
                                Text("App Info")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccessibilitySetupScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val statuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val snapshot by viewModel.screenSnapshot.collectAsStateWithLifecycle()
    val smartOutput by viewModel.smartToolOutput.collectAsStateWithLifecycle()
    val accEnabled = statuses.firstOrNull { it.kind == PermissionKind.ACCESSIBILITY }?.isGranted == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Accessibility Navigator", style = MaterialTheme.typography.headlineMedium)
                StatusPill(label = if (accEnabled) "ACTIVE" else "DISABLED", active = accEnabled)
            }

            JarvisGlassCard(highlightBorder = true) {
                Text("Why Accessibility Is Needed", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "JARVIS uses Android AccessibilityService to inspect accessible UI labels, search contacts in WhatsApp, navigate Instagram profiles/reels, scroll feeds, and read screen text on your command.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Hard Security Boundaries (Never Bypassed):", style = MaterialTheme.typography.titleMedium)
                Text(
                    "• Password & PIN entry fields\n• Biometric authentication dialogs\n• CAPTCHAs & anti-bot checks\n• Android permission & security warning dialogs\n• Payment confirmations & account verification",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.openAccessibilitySettings(context) },
                    modifier = Modifier.testTag("open_accessibility_settings_button")
                ) {
                    Text("Open Android Accessibility Settings")
                }
            }

            JarvisGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live UI Tree Inspector", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { viewModel.inspectCurrentScreen() }) {
                        Text("Inspect Now")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = snapshot?.let {
                        "Package: ${it.packageName} • Elements: ${it.nodes.size} • Protected: ${it.hasProtectedContent}\n${it.summarizeVisibleText(400)}"
                    } ?: "Tap Inspect Now after enabling Accessibility Service.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (smartOutput.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(smartOutput, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun OverlaySetupScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val overlayActive by viewModel.overlayActive.collectAsStateWithLifecycle()
    val statuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val overlayPermGranted = statuses.firstOrNull { it.kind == PermissionKind.OVERLAY }?.isGranted == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Floating JARVIS Overlay", style = MaterialTheme.typography.headlineMedium)
                StatusPill(label = if (overlayActive) "VISIBLE" else "HIDDEN", active = overlayActive)
            }

            JarvisGlassCard(highlightBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Idle Floating Orb", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap orb to expand the capsule. Drag to reposition. Long-press for quick settings.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(settings.overlaySizeDp.dp)
                            .alpha(settings.overlayOpacity.coerceIn(0.45f, 1f))
                    ) {
                        com.example.overlay.IdleOrbNebulaCanvas(
                            audioLevel = 0.2f,
                            visualState = com.example.overlay.OverlayVisualState.IDLE,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Compact Floating Capsule (~62% width)", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth(0.64f)
                            .widthIn(min = 240.dp, max = 420.dp)
                            .height(60.dp)
                            .alpha(settings.overlayOpacity.coerceIn(0.60f, 1f))
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(40.dp))
                    ) {
                        com.example.overlay.CapsuleAuroraCanvas(
                            visualState = com.example.overlay.OverlayVisualState.LISTENING,
                            audioLevel = 0.45f,
                            taskProgress = 0f,
                            compactMode = true,
                            cornerRadiusDp = 40f,
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("+", color = com.example.overlay.OverlayPalette.TextPrimary, style = MaterialTheme.typography.titleLarge)
                            Text("Ask JARVIS", color = com.example.overlay.OverlayPalette.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                            Text("×", color = com.example.overlay.OverlayPalette.TextSecondary, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Orb Size: ${settings.overlaySizeDp} dp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.overlaySizeDp.toFloat(),
                    onValueChange = { viewModel.setOverlaySize(it.toInt()) },
                    valueRange = 48f..96f
                )
                Text("Overlay Opacity: ${(settings.overlayOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.overlayOpacity,
                    onValueChange = { viewModel.setOverlayOpacity(it) },
                    valueRange = 0.45f..1.0f
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.toggleOverlay(context, !overlayActive) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("overlay_toggle_button")
                    ) {
                        Text(if (overlayActive) "Hide Overlay" else "Show Floating Orb")
                    }
                    if (overlayPermGranted) {
                        OutlinedButton(
                            onClick = {
                                com.example.overlay.JarvisOverlayService.startOverlay(
                                    context = context,
                                    openPanelImmediately = true
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("overlay_open_capsule_button")
                        ) {
                            Text("Open Capsule")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { viewModel.openOverlaySettings(context) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Grant Access")
                        }
                    }
                }
            }
        }
    }
}
