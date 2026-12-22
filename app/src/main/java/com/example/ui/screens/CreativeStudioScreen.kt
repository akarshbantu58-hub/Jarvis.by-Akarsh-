package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.SmartAiToolType
import com.example.ui.JarvisViewModel
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill

private enum class StudioProviderMode(val label: String) {
    GEMINI_APP_AUTOMATION("Gemini App (Accessibility)"),
    FIREBASE_AI_LOGIC("Firebase AI Logic (Prompt Craft)")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreativeStudioScreen(
    viewModel: JarvisViewModel,
    onOpenTaskDetail: () -> Unit = {}
) {
    val context = LocalContext.current
    val refinedOutput by viewModel.smartToolOutput.collectAsStateWithLifecycle()
    val crossAppState by viewModel.crossAppState.collectAsStateWithLifecycle()

    var providerMode by remember { mutableStateOf(StudioProviderMode.GEMINI_APP_AUTOMATION) }
    var prompt by remember { mutableStateOf("A cinematic 4K image of a futuristic city at sunset with red-orange glass towers") }
    var recipient by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var promptHistory by remember { mutableStateOf(listOf<String>()) }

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
                text = "Creative Studio",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Choose clearly between real Gemini App cross-app Accessibility automation or Firebase AI Logic prompt refinement.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(Icons.Default.AutoAwesome, contentDescription = "Provider mode")
                            Text("Provider Mode", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill(
                            label = if (providerMode == StudioProviderMode.GEMINI_APP_AUTOMATION) "3rd-Party App" else "Firebase AI",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioProviderMode.entries.forEach { mode ->
                            AssistChip(
                                onClick = { providerMode = mode },
                                label = { Text(if (providerMode == mode) "✓ ${mode.label}" else mode.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Image Prompt") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_prompt_input")
                    )

                    if (providerMode == StudioProviderMode.GEMINI_APP_AUTOMATION) {
                        Text(
                            "Runs real Accessibility steps: opens Gemini -> types prompt -> submits -> waits for image node -> downloads/shares -> opens WhatsApp -> verifies exact contact -> pauses for your confirmation before sending.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = recipient,
                            onValueChange = { recipient = it },
                            label = { Text("WhatsApp Recipient Name (exact contact)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_recipient_input")
                        )
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            label = { Text("Optional Caption") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LiquidGlassButton(
                            text = "Generate in Gemini & Send on WhatsApp",
                            onClick = {
                                if (prompt.isNotBlank() && recipient.isNotBlank()) {
                                    promptHistory = (listOf(prompt.trim()) + promptHistory).distinct().take(10)
                                    viewModel.startGeminiToWhatsAppWorkflow(prompt, recipient, caption)
                                    onOpenTaskDetail()
                                } else {
                                    viewModel.showBanner("Enter both a prompt and an exact WhatsApp recipient name.")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("studio_launch_workflow_button")
                        )
                    } else {
                        Text(
                            "Uses Firebase AI Logic to enhance your image prompt for detail, lighting, and composition. Direct binary image rendering requires an image-generation model endpoint.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LiquidGlassButton(
                            text = "Enhance Prompt with Gemini AI",
                            onClick = {
                                promptHistory = (listOf(prompt.trim()) + promptHistory).distinct().take(10)
                                viewModel.runSmartAiTool(
                                    SmartAiToolType.WRITING,
                                    "Rewrite this into a vivid, cinematic 4K image-generation prompt (single paragraph, no commentary): $prompt"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("studio_enhance_prompt_button")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, refinedOutput.ifBlank { prompt })
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Prompt"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("studio_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share prompt")
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = onOpenTaskDetail,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("studio_view_progress_button")
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "View live automation")
                            Text(if (crossAppState.isRunning) "Live (${crossAppState.completedSteps}/${crossAppState.totalSteps})" else "Task Detail")
                        }
                    }
                }
            }

            if (refinedOutput.isNotBlank()) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Enhanced Prompt Output", style = MaterialTheme.typography.titleMedium)
                        Text(refinedOutput, style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(
                            onClick = { prompt = refinedOutput },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Use This Prompt")
                        }
                    }
                }
            }

            if (promptHistory.isNotEmpty()) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Recent Prompt History", style = MaterialTheme.typography.titleMedium)
                        promptHistory.forEach { item ->
                            OutlinedButton(
                                onClick = { prompt = item },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(item.take(80), modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
