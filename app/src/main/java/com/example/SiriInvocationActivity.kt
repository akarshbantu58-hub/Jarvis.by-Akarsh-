package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.JarvisCoreState
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisCoreOrb
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.SiriEdgeGlowFrame
import com.example.ui.theme.JarvisTheme

/**
 * Lockscreen-safe Liquid Glass Siri invocation sheet launched when
 * "Hey JARVIS" triggers while the screen is off.
 */
class SiriInvocationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            val partial by viewModel.partialTranscript.collectAsStateWithLifecycle()
            val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
            val rms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                viewModel.startVoiceCommandCapture()
            }

            JarvisTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                customAccentArgb = settings.customAccentArgb
            ) {
                SiriEdgeGlowFrame(
                    coreState = if (coreState == JarvisCoreState.IDLE) JarvisCoreState.LISTENING else coreState,
                    intensity = settings.animationIntensity
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0)
                    ) { _ ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xCC020612),
                                            Color(0xF2030816)
                                        )
                                    )
                                )
                                .navigationBarsPadding()
                                .padding(20.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                JarvisCoreOrb(
                                    state = coreState,
                                    audioLevel = rms,
                                    intensity = settings.animationIntensity,
                                    size = 180.dp,
                                    onClick = { viewModel.startVoiceCommandCapture() }
                                )

                                JarvisGlassCard(highlightBorder = true) {
                                    Text(
                                        text = "J.A.R.V.I.S. • HANDS-FREE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = when {
                                            partial.isNotBlank() -> "\"$partial\""
                                            !voiceError.isNullOrBlank() -> voiceError ?: ""
                                            else -> "Listening... Speak your request."
                                        },
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { viewModel.startVoiceCommandCapture() },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Mic, contentDescription = "Listen")
                                            Spacer(Modifier.width(6.dp))
                                            Text("Listen")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                startActivity(
                                                    Intent(this@SiriInvocationActivity, MainActivity::class.java)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                                finish()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.OpenInNew, contentDescription = "Open HUD")
                                            Spacer(Modifier.width(6.dp))
                                            Text("Full HUD")
                                        }
                                        OutlinedButton(onClick = { finish() }) {
                                            Icon(Icons.Default.Close, contentDescription = "Dismiss")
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
