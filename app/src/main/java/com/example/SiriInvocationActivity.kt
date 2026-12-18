package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.core.JarvisCoreState
import com.example.ui.JarvisViewModel
import com.example.ui.components.AnimatedAIOrb
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.SiriEdgeGlowFrame
import com.example.ui.components.StatusPill
import com.example.ui.components.VoiceWaveform
import com.example.ui.theme.JarvisTheme

/**
 * Full-screen Liquid Glass Siri-style voice invocation screen launched
 * when "Hey JARVIS" triggers (including over the lockscreen or other apps).
 */
class SiriInvocationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        enableEdgeToEdge()

        setContent {
            val viewModel: JarvisViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val coreState by viewModel.coreState.collectAsStateWithLifecycle()
            val isListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
            val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
            val partial by viewModel.partialTranscript.collectAsStateWithLifecycle()
            val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
            val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
            val rms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
            val activeTask by viewModel.activeTask.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                viewModel.startVoiceCommandCapture()
            }

            // Return gracefully when TTS response completes
            LaunchedEffect(coreState) {
                if (coreState == JarvisCoreState.SUCCESS) {
                    kotlinx.coroutines.delay(1300L)
                    finish()
                }
            }

            JarvisTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                customAccentArgb = settings.customAccentArgb
            ) {
                LiquidGlassBackdrop(intensity = settings.animationIntensity) {
                    SiriEdgeGlowFrame(
                        coreState = coreState,
                        intensity = settings.animationIntensity
                    ) {
                        Scaffold(
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets(0)
                        ) { _ ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 22.dp, vertical = 18.dp)
                            ) {
                                // Top bar: Status pill & Dismiss button
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = when {
                                            isListening -> "MIC ACTIVE"
                                            isSpeaking -> "SPEAKING"
                                            coreState == JarvisCoreState.THINKING -> "THINKING"
                                            coreState == JarvisCoreState.EXECUTING -> "EXECUTING"
                                            else -> "JARVIS READY"
                                        },
                                        active = isListening || isSpeaking || coreState != JarvisCoreState.ERROR
                                    )
                                    IconButton(
                                        onClick = {
                                            viewModel.stopVoiceListening()
                                            finish()
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss assistant",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // Center Siri-style glowing orb & live transcript
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 580.dp)
                                        .fillMaxWidth()
                                        .align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    AnimatedAIOrb(
                                        state = coreState,
                                        audioLevel = rms,
                                        taskProgress = activeTask?.progressFraction ?: 0f,
                                        intensity = settings.animationIntensity,
                                        size = 240.dp,
                                        onClick = {
                                            if (isListening) viewModel.stopVoiceListening()
                                            else viewModel.startVoiceCommandCapture()
                                        }
                                    )

                                    VoiceWaveform(
                                        isActive = isListening,
                                        audioLevel = rms,
                                        isSpeaking = isSpeaking,
                                        barCount = 30,
                                        modifier = Modifier
                                            .fillMaxWidth(0.84f)
                                            .height(48.dp)
                                    )

                                    AnimatedContent(
                                        targetState = when {
                                            streamingReply.isNotBlank() -> streamingReply
                                            partial.isNotBlank() -> "\"$partial\""
                                            isListening -> "Listening..."
                                            coreState == JarvisCoreState.THINKING -> "Thinking..."
                                            coreState == JarvisCoreState.SPEAKING -> "Speaking response..."
                                            coreState == JarvisCoreState.EXECUTING -> activeTask?.currentStepTitle ?: "Executing task..."
                                            coreState == JarvisCoreState.SUCCESS -> "Done."
                                            !voiceError.isNullOrBlank() -> voiceError ?: ""
                                            else -> "Tap the orb to speak"
                                        },
                                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                                        label = "siri_transcript_anim"
                                    ) { displayText ->
                                        Text(
                                            text = displayText,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = if (!voiceError.isNullOrBlank() && partial.isBlank() && !isListening) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        )
                                    }
                                }

                                // Bottom Liquid Glass action bar
                                GlassCard(
                                    highlightBorder = true,
                                    cornerRadius = 30.dp,
                                    modifier = Modifier
                                        .widthIn(max = 580.dp)
                                        .align(Alignment.BottomCenter)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GlassButton(
                                            onClick = {
                                                if (isListening) viewModel.stopVoiceListening()
                                                else viewModel.startVoiceCommandCapture()
                                            },
                                            primary = true,
                                            modifier = Modifier.weight(1f),
                                            testTag = "siri_listen_button"
                                        ) {
                                            Icon(
                                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                                contentDescription = if (isListening) "Stop listening" else "Listen",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (isListening) "Stop" else "Listen",
                                                color = Color.White
                                            )
                                        }
                                        if (isSpeaking) {
                                            GlassButton(
                                                onClick = { viewModel.stopSpeaking() },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.VolumeOff,
                                                    contentDescription = "Stop speaking",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Mute")
                                            }
                                        }
                                        GlassButton(
                                            onClick = {
                                                startActivity(
                                                    Intent(this@SiriInvocationActivity, MainActivity::class.java)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                                finish()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInNew,
                                                contentDescription = "Open full HUD",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Full HUD")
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
}
