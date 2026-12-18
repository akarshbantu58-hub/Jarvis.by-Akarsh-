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
        AnimationIntensity.LOW -> 9000
        AnimationIntensity.BALANCED -> 5200
        AnimationIntensity.HIGH -> 3200
    }

    val transition = rememberInfiniteTransition(label = "jarvis_core_anim")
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
        label = "core_rotation"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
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
            .semantics { contentDescription = "JARVIS holographic core, status $stateLabel" }
            .testTag("jarvis_core_orb")
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxRadius = (minOf(this.size.width, this.size.height) / 2f) * 0.92f
            val boost = (audioLevel.coerceIn(0f, 1f) * 0.14f)

            // Outer ambient holographic glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = 0.28f + boost),
                        activeColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius * pulse
                ),
                radius = maxRadius * pulse,
                center = center
            )

            // Outer rotating segmented ring
            rotate(degrees = rotationAngle, pivot = center) {
                val outerR = maxRadius * 0.90f
                val strokeW = if (intensity == AnimationIntensity.LOW) 3f else 5f
                val segmentCount = if (state == JarvisCoreState.THINKING) 6 else 4
                val gapDeg = 20f
                val sweep = (360f / segmentCount) - gapDeg
                for (i in 0 until segmentCount) {
                    drawArc(
                        color = activeColor.copy(alpha = 0.85f),
                        startAngle = i * (360f / segmentCount),
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - outerR, center.y - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }

            // Counter-rotating inner holographic ring
            rotate(degrees = -rotationAngle * 1.4f, pivot = center) {
                val innerR = maxRadius * 0.72f
                drawArc(
                    color = secondaryColor.copy(alpha = 0.7f),
                    startAngle = 15f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = Offset(center.x - innerR, center.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = activeColor.copy(alpha = 0.55f),
                    startAngle = 195f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = Offset(center.x - innerR, center.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
            }

            // Speaking or Listening audio-reactive radial waveform ticks
            if ((state == JarvisCoreState.SPEAKING || state == JarvisCoreState.LISTENING) &&
                intensity != AnimationIntensity.LOW
            ) {
                val bars = 24
                val baseR = maxRadius * 0.54f
                for (i in 0 until bars) {
                    val rad = Math.toRadians((i * (360.0 / bars)) + rotationAngle * 0.4)
                    val waveFactor = if (state == JarvisCoreState.SPEAKING) {
                        0.4f + 0.6f * kotlin.math.abs(sin(Math.toRadians(rotationAngle * 3.0 + i * 28.0)).toFloat())
                    } else {
                        0.3f + audioLevel.coerceIn(0.1f, 1f)
                    }
                    val len = maxRadius * 0.14f * waveFactor
                    val start = Offset(
                        center.x + (baseR * cos(rad)).toFloat(),
                        center.y + (baseR * sin(rad)).toFloat()
                    )
                    val end = Offset(
                        center.x + ((baseR + len) * cos(rad)).toFloat(),
                        center.y + ((baseR + len) * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = activeColor.copy(alpha = 0.9f),
                        start = start,
                        end = end,
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Executing task progress arc
            if (state == JarvisCoreState.EXECUTING) {
                val progR = maxRadius * 0.80f
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = (taskProgress.coerceIn(0.05f, 1f)) * 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - progR, center.y - progR),
                    size = Size(progR * 2f, progR * 2f),
                    style = Stroke(width = 7f, cap = StrokeCap.Round)
                )
            }

            // Central reactor sphere
            val coreR = maxRadius * (0.42f + boost * 0.25f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.85f),
                        activeColor.copy(alpha = 0.78f),
                        activeColor.copy(alpha = 0.18f)
                    ),
                    center = center,
                    radius = coreR
                ),
                radius = coreR,
                center = center
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "J.A.R.V.I.S",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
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
