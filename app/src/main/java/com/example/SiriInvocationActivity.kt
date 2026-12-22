package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.core.JarvisCoreState
import com.example.ui.JarvisViewModel
import com.example.ui.components.AnimatedAssistantOrb
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.SiriEdgeGlowFrame
import com.example.ui.components.VoiceVisualizer
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisDeepRed
import com.example.ui.theme.JarvisPrimaryOrange
import com.example.ui.theme.JarvisPrimaryRed
import com.example.ui.theme.JarvisTheme

/**
 * Full-screen Red & Orange Liquid Glass wake-up interface launched when "Hey JARVIS" triggers.
 * Features a top-center dark glass capsule from which the reflective glowing orb smoothly emerges,
 * with luminous screen-edge glow reacting to Idle, Listening, Thinking, and Speaking states.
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

            // Smooth emergence from the top-center dark capsule
            var orbEmerged by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                orbEmerged = true
                viewModel.startVoiceCommandCapture()
            }

            val orbScale by animateFloatAsState(
                targetValue = if (orbEmerged) 1f else 0.16f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "top_capsule_orb_scale"
            )
            val orbOffsetY by animateDpAsState(
                targetValue = if (orbEmerged) 76.dp else 6.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "top_capsule_orb_y"
            )
            val contentAlpha by animateFloatAsState(
                targetValue = if (orbEmerged) 1f else 0f,
                animationSpec = tween(durationMillis = 360, delayMillis = 120),
                label = "wake_content_alpha"
            )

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
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                // Subtle dark glass capsule anchored near the top center of the screen
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xE8101014),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        brush = Brush.horizontalGradient(
                                            listOf(
                                                JarvisDeepRed.copy(alpha = 0.72f),
                                                JarvisPrimaryRed,
                                                JarvisPrimaryOrange,
                                                JarvisAmber,
                                                JarvisDeepRed.copy(alpha = 0.72f)
                                            )
                                        )
                                    ),
                                    shadowElevation = 18.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .widthIn(min = 148.dp)
                                        .height(38.dp)
                                        .testTag("wake_top_capsule")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(
                                                    color = when {
                                                        coreState == JarvisCoreState.ERROR -> JarvisPrimaryRed
                                                        isListening -> JarvisPrimaryOrange
                                                        isSpeaking -> JarvisAmber
                                                        coreState == JarvisCoreState.THINKING -> Color.White
                                                        else -> JarvisPrimaryRed
                                                    },
                                                    shape = RoundedCornerShape(50)
                                                )
                                        )
                                        Text(
                                            text = when {
                                                isListening -> "LISTENING"
                                                isSpeaking -> "SPEAKING"
                                                coreState == JarvisCoreState.THINKING -> "THINKING"
                                                coreState == JarvisCoreState.EXECUTING -> "EXECUTING"
                                                coreState == JarvisCoreState.ERROR -> "ERROR"
                                                else -> "JARVIS"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                // Top-right dismiss icon button (48dp touch target)
                                IconButton(
                                    onClick = {
                                        viewModel.stopVoiceListening()
                                        finish()
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(48.dp)
                                        .testTag("wake_dismiss_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss assistant",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                // Glowing reflective orb emerging smoothly from the top-center capsule
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 580.dp)
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .offset(y = orbOffsetY),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.scale(orbScale),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AnimatedAssistantOrb(
                                            state = coreState,
                                            audioLevel = rms,
                                            taskProgress = activeTask?.progressFraction ?: 0f,
                                            intensity = settings.animationIntensity,
                                            size = 228.dp,
                                            onClick = {
                                                if (isListening) viewModel.stopVoiceListening()
                                                else viewModel.startVoiceCommandCapture()
                                            }
                                        )
                                    }

                                    VoiceVisualizer(
                                        isActive = isListening,
                                        audioLevel = rms,
                                        isSpeaking = isSpeaking,
                                        barCount = 28,
                                        modifier = Modifier
                                            .fillMaxWidth(0.84f)
                                            .height(44.dp)
                                            .alpha(contentAlpha)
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
                                            else -> "How can I help?"
                                        },
                                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                                        label = "siri_transcript_anim",
                                        modifier = Modifier.alpha(contentAlpha)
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
                                LiquidGlassCard(
                                    highlightBorder = true,
                                    cornerRadius = 30.dp,
                                    modifier = Modifier
                                        .widthIn(max = 580.dp)
                                        .align(Alignment.BottomCenter)
                                        .alpha(contentAlpha)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LiquidGlassButton(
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
                                            LiquidGlassButton(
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
                                        LiquidGlassButton(
                                            onClick = {
                                                startActivity(
                                                    Intent(this@SiriInvocationActivity, MainActivity::class.java)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                                finish()
                                            },
                                            modifier = Modifier.weight(1f),
                                            testTag = "wake_open_hud_button"
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInNew,
                                                contentDescription = "Open full HUD",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Open App")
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
