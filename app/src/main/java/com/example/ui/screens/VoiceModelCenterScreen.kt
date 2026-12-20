package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.JarvisCoreState
import com.example.ui.JarvisViewModel
import com.example.ui.components.AnimatedAIOrb
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSettingsPanel
import com.example.ui.components.GlassToggle
import com.example.ui.components.StatusPill
import com.example.ui.components.VoiceWaveform
import com.example.voice.OfficialVoiceCatalog
import com.example.voice.VoiceModelManager
import com.example.voice.VoiceModelSpec
import com.example.voice.VoiceModelStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceModelCenterScreen(
    viewModel: JarvisViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val modelStatus by viewModel.neuralVoiceStatus.collectAsStateWithLifecycle()
    val installedModel by viewModel.installedNeuralModel.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.neuralDownloadProgress.collectAsStateWithLifecycle()
    val modelError by viewModel.neuralModelError.collectAsStateWithLifecycle()
    val telemetry by viewModel.neuralVoiceTelemetry.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val audioLevel by viewModel.neuralAudioLevel.collectAsStateWithLifecycle()

    var pendingCellularSpec by remember { mutableStateOf<VoiceModelSpec?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val selectedSpec = OfficialVoiceCatalog.findById(settings.neuralVoiceModelId)
        ?: OfficialVoiceCatalog.ALAN_GB_MALE

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importNeuralVoiceFromSaf(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshNeuralVoiceState()
    }

    pendingCellularSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { pendingCellularSpec = null },
            title = { Text("Download over Mobile Data?") },
            text = {
                Text(
                    "You are on a metered connection. Downloading ${spec.displayName} requires approximately " +
                        "${VoiceModelManager.formatBytes(spec.approximateSizeBytes)}. Continue?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingCellularSpec = null
                    viewModel.downloadNeuralVoiceModel(spec, allowMetered = true)
                }) { Text("Download Now") }
            },
            dismissButton = {
                TextButton(onClick = { pendingCellularSpec = null }) { Text("Wait for Wi-Fi") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Offline Voice Model?") },
            text = {
                Text("This removes the model from JARVIS private storage. Your original imported file (if any) will NOT be deleted, and AI chat remains available.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteNeuralVoiceModel()
                    showDeleteConfirm = false
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val freeSpace = remember(modelStatus, installedModel) { viewModel.getNeuralVoiceFreeSpaceBytes() }
    val usedSpace = remember(modelStatus, installedModel) { viewModel.getNeuralVoiceUsedSpaceBytes() }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Header & Status
            item {
                GlassCard(highlightBorder = modelStatus == VoiceModelStatus.READY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AnimatedAIOrb(
                            state = when {
                                isSpeaking -> JarvisCoreState.SPEAKING
                                modelStatus == VoiceModelStatus.DOWNLOADING || modelStatus == VoiceModelStatus.INSTALLING -> JarvisCoreState.EXECUTING
                                modelStatus == VoiceModelStatus.ERROR -> JarvisCoreState.ERROR
                                modelStatus == VoiceModelStatus.READY -> JarvisCoreState.SUCCESS
                                else -> JarvisCoreState.IDLE
                            },
                            audioLevel = if (isSpeaking) audioLevel else 0f,
                            taskProgress = (downloadProgress?.percent ?: 0) / 100f,
                            intensity = settings.animationIntensity,
                            size = 78.dp,
                            showLabel = false
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Offline Neural Voice Center",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Sherpa-ONNX • Piper/VITS • Small APK (no bundled model)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusPill(
                                label = modelStatus.label,
                                active = modelStatus == VoiceModelStatus.READY
                            )
                        }
                    }

                    AnimatedVisibility(visible = isSpeaking) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            VoiceWaveform(
                                isActive = true,
                                audioLevel = audioLevel,
                                isSpeaking = true,
                                modifier = Modifier.fillMaxWidth().height(34.dp)
                            )
                        }
                    }
                }
            }

            // Honest Online vs Offline separation banner
            item {
                GlassCard(cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline Speech vs Online AI Chat", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Voice generation runs 100% locally in airplane mode after installation. No fallback to Google, Samsung, or Android system TTS. AI chat replies still require internet for cloud Gemini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Error / Troubleshooting Card
            if (!modelError.isNullOrBlank() || !telemetry.nativeRuntimeAvailable) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(8.dp))
                                Text("Status & Troubleshooting", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            }
                            if (!modelError.isNullOrBlank()) {
                                Text(modelError.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            }
                            if (!telemetry.nativeRuntimeAvailable) {
                                Text(telemetry.runtimeStatusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Choose Official Model Spec
            item {
                GlassSettingsPanel(
                    title = "Select Official Male Voice Model",
                    subtitle = "Source: official k2-fsa/sherpa-onnx GitHub tts-models release (original voice character, no celebrity imitation)."
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OfficialVoiceCatalog.all.forEach { spec ->
                            FilterChip(
                                selected = selectedSpec.id == spec.id,
                                onClick = { viewModel.selectNeuralVoiceModel(spec.id) },
                                label = { Text("${spec.displayName} (~${VoiceModelManager.formatBytes(spec.approximateSizeBytes)})") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(selectedSpec.characterNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Option A: Import from Device (SAF, works offline)
            item {
                GlassSettingsPanel(
                    title = "Option A • Import from Device (Offline)",
                    subtitle = "Uses Android Storage Access Framework. No broad storage permissions. Never deletes your original file."
                ) {
                    GlassButton(
                        onClick = {
                            safImportLauncher.launch(
                                arrayOf("application/x-bzip2", "application/x-tar", "application/zip", "application/octet-stream", "*/*")
                            )
                        },
                        enabled = modelStatus != VoiceModelStatus.DOWNLOADING && modelStatus != VoiceModelStatus.INSTALLING,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "voice_import_saf_button"
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import Voice Model (.tar.bz2 / .tar / .zip)")
                    }
                }
            }

            // Option B: Download inside JARVIS
            item {
                GlassSettingsPanel(
                    title = "Option B • Download Inside JARVIS",
                    subtitle = "Requires internet • Download size: ~${VoiceModelManager.formatBytes(selectedSpec.approximateSizeBytes)} • Supports pause, resume & cancel."
                ) {
                    val prog = downloadProgress
                    if (prog != null && (modelStatus == VoiceModelStatus.DOWNLOADING || modelStatus == VoiceModelStatus.PAUSED)) {
                        Text(
                            text = "${prog.percent}% • ${VoiceModelManager.formatBytes(prog.downloadedBytes)} / ${VoiceModelManager.formatBytes(prog.totalBytes)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { prog.percent / 100f },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                        )
                        Spacer(Modifier.height(6.dp))
                        val speedLabel = if (prog.speedBytesPerSec > 0L) "${VoiceModelManager.formatBytes(prog.speedBytesPerSec)}/s" else if (prog.isPaused) "Paused" else "Connecting..."
                        val etaLabel = prog.etaSeconds?.takeIf { it > 0L }?.let { " • ETA ${it}s" }.orEmpty()
                        Text(speedLabel + etaLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (modelStatus == VoiceModelStatus.DOWNLOADING) {
                                GlassButton(onClick = { viewModel.pauseNeuralVoiceDownload() }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pause")
                                }
                            } else {
                                GlassButton(
                                    onClick = { viewModel.downloadNeuralVoiceModel(selectedSpec, allowMetered = settings.neuralAllowCellular) },
                                    primary = true,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Resume", color = Color.White)
                                }
                            }
                            GlassButton(onClick = { viewModel.cancelNeuralVoiceOperation() }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel")
                            }
                        }
                    } else {
                        GlassButton(
                            onClick = {
                                if (viewModel.isOnMeteredNetwork() && !settings.neuralAllowCellular) {
                                    pendingCellularSpec = selectedSpec
                                } else {
                                    viewModel.downloadNeuralVoiceModel(selectedSpec, allowMetered = settings.neuralAllowCellular)
                                }
                            },
                            enabled = modelStatus != VoiceModelStatus.INSTALLING,
                            primary = true,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "voice_download_model_button"
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (modelStatus == VoiceModelStatus.ERROR) "Retry Download" else "Download Voice Model",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(6.dp))
                                Text("Allow mobile data downloads", style = MaterialTheme.typography.bodySmall)
                            }
                            GlassToggle(
                                checked = settings.neuralAllowCellular,
                                onCheckedChange = { viewModel.setNeuralAllowCellular(it) },
                                contentDescriptionLabel = "Allow mobile data download"
                            )
                        }
                    }
                }
            }

            // Installed Model Info & Management
            installedModel?.let { info ->
                item {
                    GlassSettingsPanel(
                        title = "Installed Model",
                        subtitle = info.displayName,
                        highlightBorder = true
                    ) {
                        val dateStr = remember(info.installedAtMillis) {
                            SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()).format(Date(info.installedAtMillis))
                        }
                        Text("Version: ${info.version} (${info.accent})", style = MaterialTheme.typography.bodySmall)
                        Text("Size: ${VoiceModelManager.formatBytes(info.totalSizeBytes)} • Source: ${info.sourceMethod}", style = MaterialTheme.typography.bodySmall)
                        Text("Installed: $dateStr", style = MaterialTheme.typography.bodySmall)
                        Text("ONNX File: ${info.onnxFileName} • eSpeak data: ${if (info.hasEspeakDataDir) "Present" else "Missing"}", style = MaterialTheme.typography.bodySmall)
                        Text("SHA-256: ${info.sha256Digest.take(20)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(
                                onClick = { if (isSpeaking) viewModel.stopSpeaking() else viewModel.previewNeuralVoice() },
                                primary = true,
                                testTag = "voice_preview_button"
                            ) {
                                Icon(if (isSpeaking) Icons.Default.Stop else Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text(if (isSpeaking) "Stop Preview" else "Preview Voice", color = Color.White)
                            }
                            OutlinedButton(onClick = { viewModel.downloadNeuralVoiceModel(selectedSpec, allowMetered = settings.neuralAllowCellular) }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reinstall")
                            }
                            OutlinedButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Delivery & 4 GB Tablet Performance Settings
            item {
                GlassSettingsPanel(
                    title = "Voice Delivery & Tablet Tuning",
                    subtitle = "Optimized for CPU inference on ~4 GB RAM Android tablets."
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-speak AI replies offline", style = MaterialTheme.typography.bodyMedium)
                        GlassToggle(
                            checked = settings.neuralAutoSpeakReplies,
                            onCheckedChange = { viewModel.setNeuralAutoSpeak(it) },
                            contentDescriptionLabel = "Auto-speak AI replies"
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Speaking Rate: ${"%.2f".format(settings.neuralVoiceRate)}x", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.neuralVoiceRate,
                        onValueChange = { viewModel.setNeuralVoiceRate(it) },
                        valueRange = 0.65f..1.45f
                    )
                    Text("Voice Pitch (playback shift): ${"%.2f".format(settings.neuralVoicePitch)}x", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.neuralVoicePitch,
                        onValueChange = { viewModel.setNeuralVoicePitch(it) },
                        valueRange = 0.85f..1.15f
                    )
                    Text("Volume: ${(settings.neuralVoiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.neuralVoiceVolume,
                        onValueChange = { viewModel.setNeuralVoiceVolume(it) },
                        valueRange = 0.1f..1.0f
                    )
                    Text("CPU Threads (1–4, 2 recommended for 4 GB RAM)", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4).forEach { count ->
                            AssistChip(
                                onClick = { viewModel.setNeuralCpuThreads(count) },
                                label = { Text(if (settings.neuralCpuThreads == count) "✓ $count" else "$count") }
                            )
                        }
                    }
                }
            }

            // Storage & Live Telemetry
            item {
                GlassSettingsPanel(title = "Storage & Performance Telemetry") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Used by voice models: ${VoiceModelManager.formatBytes(usedSpace)} • Device free: ${VoiceModelManager.formatBytes(freeSpace)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Runtime: ${if (telemetry.nativeRuntimeAvailable) "Sherpa-ONNX Present" else "AAR Missing"} • Sample Rate: ${telemetry.lastSampleRateHz} Hz",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Last Inference: ${telemetry.lastInferenceLatencyMs} ms • Audio: ${telemetry.lastAudioDurationMs} ms • Native Heap: ${telemetry.estimatedNativeRamMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
