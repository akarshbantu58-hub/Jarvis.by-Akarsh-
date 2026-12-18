package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.JarvisCoreState
import com.example.settings.AnimationIntensity
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisCoreOrb(
    state: JarvisCoreState,
    audioLevel: Float = 0f,
    taskProgress: Float = 0f,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    size: Dp = 196.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val activeColor = when (state) {
        JarvisCoreState.ERROR -> errorColor
        JarvisCoreState.EXECUTING -> secondaryColor
        else -> primaryColor
    }

    val durationMs = when (intensity) {
        AnimationIntensity.LOW -> 8400
        AnimationIntensity.BALANCED -> 4600
        AnimationIntensity.HIGH -> 2800
    }

    val transition = rememberInfiniteTransition(label = "jarvis_siri_core")
    val rotationAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == JarvisCoreState.THINKING) (durationMs / 2) else durationMs,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "siri_rotation"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "siri_pulse"
    )

    val stateLabel = when (state) {
        JarvisCoreState.IDLE -> "STANDBY"
        JarvisCoreState.LISTENING -> "LISTENING"
        JarvisCoreState.THINKING -> "THINKING"
        JarvisCoreState.SPEAKING -> "SPEAKING"
        JarvisCoreState.EXECUTING -> "EXECUTING"
        JarvisCoreState.ERROR -> "ATTENTION"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "JARVIS Liquid Glass core, status $stateLabel" }
            .testTag("jarvis_core_orb")
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxRadius = (minOf(this.size.width, this.size.height) / 2f) * 0.92f
            val boost = audioLevel.coerceIn(0f, 1f) * 0.16f

            // 1. Multi-spectrum Siri aura halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = 0.34f + boost),
                        Color(0xFF6366F1).copy(alpha = 0.18f),
                        Color(0xFFEC4899).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius * pulse
                ),
                radius = maxRadius * pulse,
                center = center
            )

            // 2. Iridescent swirling Liquid Glass rim
            rotate(degrees = rotationAngle, pivot = center) {
                val rimR = maxRadius * 0.84f
                val spectrum = listOf(
                    activeColor,
                    Color(0xFF38BDF8),
                    Color(0xFF818CF8),
                    Color(0xFFC084FC),
                    Color(0xFFF472B6),
                    activeColor
                )
                drawCircle(
                    brush = Brush.sweepGradient(colors = spectrum, center = center),
                    radius = rimR,
                    center = center,
                    style = Stroke(width = if (intensity == AnimationIntensity.LOW) 4f else 7f)
                )
            }

            // 3. Translucent frosted glass sphere backing
            val glassR = maxRadius * 0.78f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0A1428).copy(alpha = 0.82f),
                        Color(0xFF040914).copy(alpha = 0.92f)
                    ),
                    center = center,
                    radius = glassR
                ),
                radius = glassR,
                center = center
            )

            // 4. Overlapping Siri liquid ribbons inside the glass orb
            if (intensity != AnimationIntensity.LOW) {
                val ribbonCount = 3
                for (i in 0 until ribbonCount) {
                    val offsetDeg = rotationAngle * (if (i % 2 == 0) 1.2f else -1.5f) + (i * 120f)
                    rotate(degrees = offsetDeg, pivot = center) {
                        val lobeOffset = Offset(
                            center.x + (maxRadius * 0.14f),
                            center.y
                        )
                        val lobeColor = when (i) {
                            0 -> activeColor
                            1 -> Color(0xFFA855F7)
                            else -> Color(0xFFEC4899)
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    lobeColor.copy(alpha = 0.55f + boost),
                                    lobeColor.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = lobeOffset,
                                radius = maxRadius * 0.56f
                            ),
                            radius = maxRadius * 0.56f,
                            center = lobeOffset
                        )
                    }
                }
            }

            // 5. Audio-reactive radial Siri waveform
            if ((state == JarvisCoreState.SPEAKING || state == JarvisCoreState.LISTENING) &&
                intensity != AnimationIntensity.LOW
            ) {
                val bars = 28
                val baseR = maxRadius * 0.52f
                for (i in 0 until bars) {
                    val rad = Math.toRadians((i * (360.0 / bars)) + rotationAngle * 0.5)
                    val waveFactor = if (state == JarvisCoreState.SPEAKING) {
                        0.45f + 0.55f * abs(sin(Math.toRadians(rotationAngle * 3.2 + i * 24.0)).toFloat())
                    } else {
                        0.32f + audioLevel.coerceIn(0.12f, 1f)
                    }
                    val len = maxRadius * 0.15f * waveFactor
                    drawLine(
                        color = Color.White.copy(alpha = 0.88f),
                        start = Offset(
                            center.x + (baseR * cos(rad)).toFloat(),
                            center.y + (baseR * sin(rad)).toFloat()
                        ),
                        end = Offset(
                            center.x + ((baseR + len) * cos(rad)).toFloat(),
                            center.y + ((baseR + len) * sin(rad)).toFloat()
                        ),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 6. Task execution arc
            if (state == JarvisCoreState.EXECUTING) {
                val progR = maxRadius * 0.88f
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = taskProgress.coerceIn(0.06f, 1f) * 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - progR, center.y - progR),
                    size = Size(progR * 2f, progR * 2f),
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
            }

            // 7. Apple Liquid Glass top specular highlight arc
            val specR = maxRadius * 0.72f
            drawArc(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        Color.Transparent
                    )
                ),
                startAngle = -145f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(center.x - specR, center.y - specR),
                size = Size(specR * 2f, specR * 2f),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "J.A.R.V.I.S",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = activeColor
            )
        }
    }
}
