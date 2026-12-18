package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.JarvisCoreState
import com.example.settings.AnimationIntensity
import com.example.ui.components.JarvisCoreOrb
import com.example.ui.components.JarvisGlassCard
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    intensity: AnimationIntensity,
    onFinished: () -> Unit
) {
    LaunchedEffect(Unit) {
        delay(1500)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_jarvis_banner_1797603003680),
            contentDescription = "JARVIS holographic background",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.32f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.85f)
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            JarvisCoreOrb(
                state = JarvisCoreState.THINKING,
                intensity = intensity,
                size = 220.dp
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "J.A.R.V.I.S. AI",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "AUTONOMOUS HANDS-FREE PERSONAL OPERATOR",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun OnboardingScreen(
    initialName: String,
    onSaveName: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onFinish: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var nameInput by remember { mutableStateOf(initialName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            JarvisCoreOrb(
                state = if (step == 1) JarvisCoreState.LISTENING else JarvisCoreState.IDLE,
                size = 156.dp
            )

            Text(
                text = when (step) {
                    0 -> "Welcome to JARVIS AI"
                    1 -> "Privacy & Explicit Control"
                    else -> "Ready for Hands-Free Operation"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            JarvisGlassCard(highlightBorder = true) {
                when (step) {
                    0 -> {
                        Text(
                            text = "JARVIS combines local voice capture, Android Accessibility navigation, a floating orb overlay, and multi-step autonomous task planning.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("How should JARVIS address you?") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_name_input")
                        )
                    }
                    1 -> {
                        OnboardingFeatureRow(
                            icon = Icons.Default.Mic,
                            title = "Transparent Voice Capture",
                            desc = "Wake-word listening runs only when enabled with a visible persistent notification and Stop button."
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OnboardingFeatureRow(
                            icon = Icons.Default.AccessibilityNew,
                            title = "Safe Accessibility Navigation",
                            desc = "JARVIS inspects accessible UI elements and never touches passwords, biometrics, CAPTCHAs, or payments."
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OnboardingFeatureRow(
                            icon = Icons.Default.Security,
                            title = "Confirmation Before Action",
                            desc = "WhatsApp messages and Instagram likes, follows, or comments always wait for your explicit approval."
                        )
                    }
                    else -> {
                        OnboardingFeatureRow(
                            icon = Icons.Default.Layers,
                            title = "Optional System Integrations",
                            desc = "Enable Microphone, Accessibility Service, Floating Overlay, and Default Assistant whenever you are ready."
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onOpenPermissions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_permissions_button")
                        ) {
                            Text("Review Permission Dashboard")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier.testTag("onboarding_back_button")
                    ) {
                        Text("Back")
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                Button(
                    onClick = {
                        if (step == 0) onSaveName(nameInput)
                        if (step < 2) {
                            step++
                        } else {
                            onSaveName(nameInput)
                            onFinish()
                        }
                    },
                    modifier = Modifier.testTag("onboarding_next_button")
                ) {
                    Text(if (step < 2) "Continue" else "Launch JARVIS HUD")
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
