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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.JarvisViewModel
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill
import com.example.voice.elevenlabs.ElevenLabsCatalog
import com.example.voice.elevenlabs.ElevenLabsConnectionState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElevenLabsVoiceScreen(viewModel: JarvisViewModel) {
    val config by viewModel.elevenLabsConfig.collectAsStateWithLifecycle()
    val diagnostics by viewModel.elevenLabsDiagnostics.collectAsStateWithLifecycle()
    val voices by viewModel.elevenLabsVoices.collectAsStateWithLifecycle()
    val isPlaying by viewModel.elevenLabsPlaying.collectAsStateWithLifecycle()

    var apiKeyInput by remember { mutableStateOf("") }
    var voiceIdInput by remember(config.voiceId) { mutableStateOf(config.voiceId) }
    var previewText by remember { mutableStateOf("Systems online. I am JARVIS, ready to assist you.") }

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
                text = "ElevenLabs Neural Voice",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Your ElevenLabs API key is encrypted locally with Android Keystore AES-256-GCM and never logged or hardcoded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Status Card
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
                            Icon(Icons.Default.GraphicEq, contentDescription = "ElevenLabs connection status")
                            Text("Provider Status", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill(
                            label = diagnostics.state.name,
                            color = when (diagnostics.state) {
                                ElevenLabsConnectionState.CONNECTED -> MaterialTheme.colorScheme.secondary
                                ElevenLabsConnectionState.AUTH_FAILED,
                                ElevenLabsConnectionState.ERROR,
                                ElevenLabsConnectionState.QUOTA_EXCEEDED -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Text(diagnostics.summaryText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable ElevenLabs Voice", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = config.enabled,
                            onCheckedChange = { viewModel.updateElevenLabsConfig { c -> c.copy(enabled = it) } }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Fallback to Offline Neural Voice", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = config.fallbackToOfflineVoice,
                            onCheckedChange = { viewModel.updateElevenLabsConfig { c -> c.copy(fallbackToOfflineVoice = it) } }
                        )
                    }
                }
            }

            // Key Management Card
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Key, contentDescription = "Encrypted API key")
                        Text("API Key (Keystore Encrypted)", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = {
                            Text(if (diagnostics.hasApiKey) "Replace saved key (hidden)" else "Enter ElevenLabs API key")
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("elevenlabs_api_key_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassButton(
                            text = "Save & Test",
                            onClick = {
                                if (apiKeyInput.isNotBlank()) {
                                    viewModel.saveElevenLabsApiKey(apiKeyInput)
                                    apiKeyInput = ""
                                }
                                viewModel.testElevenLabsConnection()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("elevenlabs_test_button")
                        )
                        OutlinedButton(
                            onClick = { viewModel.clearElevenLabsApiKey() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("elevenlabs_clear_key_button")
                        ) {
                            Text("Clear Key")
                        }
                    }
                }
            }

            // Voice & Synthesis Controls
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Voice Synthesis Parameters", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = voiceIdInput,
                        onValueChange = {
                            voiceIdInput = it
                            viewModel.updateElevenLabsConfig { c -> c.copy(voiceId = it) }
                        },
                        label = { Text("Voice ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (voices.isNotEmpty()) {
                        Text("Fetched Account Voices", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            voices.take(12).forEach { v ->
                                AssistChip(
                                    onClick = {
                                        voiceIdInput = v.voiceId
                                        viewModel.updateElevenLabsConfig { c -> c.copy(voiceId = v.voiceId) }
                                    },
                                    label = { Text(if (config.voiceId == v.voiceId) "✓ ${v.name}" else v.name) }
                                )
                            }
                        }
                    }

                    Text("Model", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ElevenLabsCatalog.supportedModels.forEach { m ->
                            AssistChip(
                                onClick = { viewModel.updateElevenLabsConfig { c -> c.copy(modelId = m) } },
                                label = { Text(if (config.modelId == m) "✓ $m" else m) }
                            )
                        }
                    }

                    Text("Output Format", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ElevenLabsCatalog.supportedFormats.forEach { fmt ->
                            AssistChip(
                                onClick = { viewModel.updateElevenLabsConfig { c -> c.copy(outputFormat = fmt) } },
                                label = { Text(if (config.outputFormat == fmt) "✓ $fmt" else fmt) }
                            )
                        }
                    }

                    Text("Stability: ${"%.2f".format(config.stability)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.stability,
                        onValueChange = { viewModel.updateElevenLabsConfig { c -> c.copy(stability = it) } },
                        valueRange = 0f..1f
                    )
                    Text("Similarity Boost: ${"%.2f".format(config.similarityBoost)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.similarityBoost,
                        onValueChange = { viewModel.updateElevenLabsConfig { c -> c.copy(similarityBoost = it) } },
                        valueRange = 0f..1f
                    )
                    Text("Speed: ${"%.2f".format(config.speed)}x", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.speed,
                        onValueChange = { viewModel.updateElevenLabsConfig { c -> c.copy(speed = it) } },
                        valueRange = 0.7f..1.2f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Streaming Mode", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = config.streamingEnabled,
                            onCheckedChange = { viewModel.updateElevenLabsConfig { c -> c.copy(streamingEnabled = it) } }
                        )
                    }
                }
            }

            // Voice Preview
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Voice Preview", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = previewText,
                        onValueChange = { previewText = it },
                        label = { Text("Sample text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassButton(
                            text = if (isPlaying) "Playing..." else "Preview Voice",
                            onClick = { viewModel.previewElevenLabsVoice(previewText) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("elevenlabs_preview_button")
                        )
                        OutlinedButton(
                            onClick = { viewModel.stopElevenLabsPlayback() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("elevenlabs_stop_button")
                        ) {
                            Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = "Stop playback")
                            Text("Stop")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
