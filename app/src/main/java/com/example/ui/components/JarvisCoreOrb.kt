package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable Siri-inspired Liquid Glass AI orb supporting all 8 states:
 * IDLE, ACTIVATING, LISTENING, THINKING, SPEAKING, EXECUTING, SUCCESS, ERROR.
 * Respects reduced-motion settings and scales particle/ribbon effects automatically
 * for lower-RAM devices (such as Samsung Galaxy Tab A9).
 */
@Composable
fun AnimatedAIOrb(
    state: JarvisCoreState,
    audioLevel: Float = 0f,
    taskProgress: Float = 0f,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    size: Dp = 200.dp,
    showLabel: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val effective = rememberEffectiveAnimationIntensity(intensity)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error

    val targetAccent = when (state) {
        JarvisCoreState.ERROR -> Color(0xFFFF453A)
        JarvisCoreState.EXECUTING -> secondaryColor
        JarvisCoreState.SUCCESS -> Color(0xFFFFB347)
        JarvisCoreState.THINKING -> Color(0xFFFF8A24)
        else -> primaryColor
    }
    val activeColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(320),
        label = "orb_accent"
    )

    val targetScale = when (state) {
        JarvisCoreState.IDLE -> 0.88f
        JarvisCoreState.ACTIVATING -> 1.06f
        JarvisCoreState.LISTENING -> 1.00f + audioLevel.coerceIn(0f, 1f) * 0.08f
        JarvisCoreState.THINKING -> 0.96f
        JarvisCoreState.SPEAKING -> 1.02f
        JarvisCoreState.EXECUTING -> 0.95f
        JarvisCoreState.SUCCESS -> 1.04f
        JarvisCoreState.ERROR -> 0.94f
    }
    val smoothScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(if (state == JarvisCoreState.LISTENING) 110 else 360),
        label = "orb_scale"
    )

    val smoothAudio by animateFloatAsState(
        targetValue = if (state == JarvisCoreState.LISTENING) audioLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(90),
        label = "orb_audio"
    )

    val baseDurationMs = when (effective) {
        AnimationIntensity.LOW -> 9000
        AnimationIntensity.BALANCED -> 4600
        AnimationIntensity.HIGH -> 2800
    }

    val transition = rememberInfiniteTransition(label = "jarvis_liquid_orb")
    val rotationAngle = if (effective == AnimationIntensity.LOW) {
        0f
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        JarvisCoreState.THINKING -> (baseDurationMs / 2)
                        JarvisCoreState.ACTIVATING -> (baseDurationMs / 2)
                        JarvisCoreState.IDLE -> (baseDurationMs * 1.4f).toInt()
                        else -> baseDurationMs
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_rotation"
        ).value
    }

    val breath = if (effective == AnimationIntensity.LOW) {
        1f
    } else {
        transition.animateFloat(
            initialValue = 0.93f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_breath"
        ).value
    }

    val ringExpand = if (effective == AnimationIntensity.LOW) {
        0.5f
    } else {
        transition.animateFloat(
            initialValue = 0.0f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_expand_ring"
        ).value
    }

    val stateLabel = when (state) {
        JarvisCoreState.IDLE -> "STANDBY"
        JarvisCoreState.ACTIVATING -> "ACTIVATING"
        JarvisCoreState.LISTENING -> "LISTENING"
        JarvisCoreState.THINKING -> "THINKING"
        JarvisCoreState.SPEAKING -> "SPEAKING"
        JarvisCoreState.EXECUTING -> "EXECUTING"
        JarvisCoreState.SUCCESS -> "COMPLETE"
        JarvisCoreState.ERROR -> "ATTENTION"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "JARVIS Liquid Glass orb, status $stateLabel" }
            .testTag("jarvis_core_orb")
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxRadius = (minOf(this.size.width, this.size.height) / 2f) * 0.90f * smoothScale
            val audioBoost = smoothAudio * 0.16f

            // 1. Multi-spectrum ambient aurora halo
            val haloColors = when (state) {
                JarvisCoreState.ERROR -> listOf(
                    errorColor.copy(alpha = 0.36f),
                    Color(0xFFFF7043).copy(alpha = 0.14f),
                    Color.Transparent
                )
                JarvisCoreState.SUCCESS -> listOf(
                    Color(0xFFFFB347).copy(alpha = 0.44f),
                    Color.White.copy(alpha = 0.20f),
                    Color.Transparent
                )
                else -> listOf(
                    activeColor.copy(alpha = 0.38f + audioBoost),
                    Color(0xFFFF8A24).copy(alpha = 0.24f),
                    Color(0xFFA81724).copy(alpha = 0.16f),
                    Color.Transparent
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = haloColors,
                    center = center,
                    radius = maxRadius * breath * 1.12f
                ),
                radius = maxRadius * breath * 1.12f,
                center = center
            )

            // 2. Expanding energy wave ring for ACTIVATING or SUCCESS
            if ((state == JarvisCoreState.ACTIVATING || state == JarvisCoreState.SUCCESS) &&
                effective != AnimationIntensity.LOW
            ) {
                val expandR = maxRadius * (0.72f + ringExpand * 0.38f)
                val ringAlpha = (1f - ringExpand).coerceIn(0f, 1f) * 0.78f
                drawCircle(
                    color = (if (state == JarvisCoreState.SUCCESS) Color(0xFF7DD3FC) else activeColor).copy(alpha = ringAlpha),
                    radius = expandR,
                    center = center,
                    style = Stroke(width = 4.dp.toPx() * (1f - ringExpand * 0.5f))
                )
            }

            // 3. Outer iridescent sweep rim
            rotate(degrees = rotationAngle, pivot = center) {
                val rimR = maxRadius * 0.80f
                val spectrum = if (state == JarvisCoreState.ERROR) {
                    listOf(errorColor, Color(0xFFFF7043), Color(0xFFFFB4AB), errorColor)
                } else {
                    listOf(
                        Color(0xFFA81724),
                        Color(0xFFFF3B30),
                        Color(0xFFFF8A24),
                        Color(0xFFFFB347),
                        Color.White,
                        Color(0xFFFF3B30),
                        Color(0xFFA81724)
                    )
                }
                drawCircle(
                    brush = Brush.sweepGradient(colors = spectrum, center = center),
                    radius = rimR,
                    center = center,
                    style = Stroke(width = if (effective == AnimationIntensity.LOW) 4f else 6.5f)
                )
            }

            // 4. Translucent dark glass sphere backing
            val glassR = maxRadius * 0.74f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0E1D3B).copy(alpha = 0.84f),
                        Color(0xFF040916).copy(alpha = 0.94f)
                    ),
                    center = center,
                    radius = glassR
                ),
                radius = glassR,
                center = center
            )

            // 5. Flowing liquid-glass energy lobes inside the sphere
            if (effective != AnimationIntensity.LOW) {
                val lobeCount = if (effective == AnimationIntensity.HIGH) 4 else 3
                for (i in 0 until lobeCount) {
                    val dir = if (i % 2 == 0) 1.25f else -1.5f
                    val deg = rotationAngle * dir + (i * (360f / lobeCount))
                    rotate(degrees = deg, pivot = center) {
                        val lobeCenter = Offset(center.x + (maxRadius * (0.14f + audioBoost * 0.35f)), center.y)
                        val lobeColor = when {
                            state == JarvisCoreState.ERROR -> errorColor
                            i == 0 -> Color(0xFFFF3B30)
                            i == 1 -> Color(0xFFFF8A24)
                            i == 2 -> Color(0xFFFFB347)
                            else -> Color.White
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    lobeColor.copy(alpha = 0.56f + audioBoost),
                                    lobeColor.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = lobeCenter,
                                radius = maxRadius * 0.50f
                            ),
                            radius = maxRadius * 0.50f,
                            center = lobeCenter,
                            blendMode = BlendMode.Screen
                        )
                    }
                }
            }

            // 6. Flowing liquid sine ribbon wave inside the sphere when LISTENING or SPEAKING
            if ((state == JarvisCoreState.LISTENING || state == JarvisCoreState.SPEAKING) &&
                effective != AnimationIntensity.LOW
            ) {
                val amp = if (state == JarvisCoreState.SPEAKING) {
                    maxRadius * 0.16f
                } else {
                    maxRadius * (0.04f + smoothAudio * 0.22f)
                }
                val path = Path()
                val startX = center.x - glassR * 0.78f
                val endX = center.x + glassR * 0.78f
                val steps = 36
                val phaseRad = rotationAngle * (PI / 180.0) * 3.0
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    val x = startX + (endX - startX) * t
                    val env = sin(t * PI).toFloat()
                    val y = center.y + sin(t * PI * 3.0 + phaseRad).toFloat() * amp * env
                    if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFA81724), Color(0xFFFF3B30), Color(0xFFFFB347), Color.White)
                    ),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round),
                    alpha = 0.85f
                )
            }

            // 7. Bioluminescent starburst light rays & spark particles (THINKING / LISTENING / ACTIVATING / EXECUTING)
            if (effective != AnimationIntensity.LOW &&
                (state == JarvisCoreState.THINKING ||
                    state == JarvisCoreState.LISTENING ||
                    state == JarvisCoreState.ACTIVATING ||
                    state == JarvisCoreState.EXECUTING)
            ) {
                val count = if (state == JarvisCoreState.THINKING || state == JarvisCoreState.EXECUTING) 56 else 36
                val innerR = maxRadius * 0.34f
                for (i in 0 until count) {
                    val deg = (rotationAngle * 0.65) + i * (360.0 / count)
                    val rad = Math.toRadians(deg)
                    val pulse = 0.55f + 0.45f * abs(sin(Math.toRadians(rotationAngle * 2.1 + i * 29.0)).toFloat())
                    val endR = maxRadius * (0.64f + 0.28f * pulse)
                    val cosA = cos(rad).toFloat()
                    val sinA = sin(rad).toFloat()
                    val sparkColor = if (i % 3 == 0) Color.White else Color(0xFFD6E9FF)
                    if (i % 2 == 0) {
                        drawLine(
                            color = sparkColor.copy(alpha = 0.52f * pulse),
                            start = Offset(center.x + cosA * innerR, center.y + sinA * innerR),
                            end = Offset(center.x + cosA * endR, center.y + sinA * endR),
                            strokeWidth = if (i % 6 == 0) 2.2f else 1.3f,
                            cap = StrokeCap.Round
                        )
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = 0.82f * pulse),
                        radius = if (i % 5 == 0) 2.6f else 1.6f,
                        center = Offset(center.x + cosA * (endR + 4f), center.y + sinA * (endR + 4f))
                    )
                }
            }

            // 8. Radial voice bars when speaking or actively listening with mic input
            if (state == JarvisCoreState.SPEAKING || (state == JarvisCoreState.LISTENING && smoothAudio > 0.03f)) {
                val bars = if (effective == AnimationIntensity.LOW) 16 else 28
                val baseR = maxRadius * 0.56f
                for (i in 0 until bars) {
                    val rad = Math.toRadians((i * (360.0 / bars)) + rotationAngle * 0.4)
                    val factor = if (state == JarvisCoreState.SPEAKING) {
                        0.40f + 0.60f * abs(sin(Math.toRadians(rotationAngle * 3.0 + i * 26.0)).toFloat())
                    } else {
                        0.22f + smoothAudio * 0.78f
                    }
                    val len = maxRadius * 0.14f * factor
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = Offset(
                            center.x + (baseR * cos(rad)).toFloat(),
                            center.y + (baseR * sin(rad)).toFloat()
                        ),
                        end = Offset(
                            center.x + ((baseR + len) * cos(rad)).toFloat(),
                            center.y + ((baseR + len) * sin(rad)).toFloat()
                        ),
                        strokeWidth = 2.8f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 9. Executing progress arc
            if (state == JarvisCoreState.EXECUTING) {
                val progR = maxRadius * 0.88f
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - progR, center.y - progR),
                    size = Size(progR * 2f, progR * 2f),
                    style = Stroke(width = 5.5f)
                )
                drawArc(
                    brush = Brush.sweepGradient(listOf(Color(0xFFA81724), Color(0xFFFF3B30), Color(0xFFFF8A24), Color(0xFFFFB347), Color.White)),
                    startAngle = -90f,
                    sweepAngle = taskProgress.coerceIn(0.08f, 1f) * 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - progR, center.y - progR),
                    size = Size(progR * 2f, progR * 2f),
                    style = Stroke(width = 5.5f, cap = StrokeCap.Round)
                )
            }

            // 10. Top liquid-glass specular reflection arc
            val specR = maxRadius * 0.68f
            drawArc(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.50f),
                        Color.Transparent
                    )
                ),
                startAngle = -148f,
                sweepAngle = 116f,
                useCenter = false,
                topLeft = Offset(center.x - specR, center.y - specR),
                size = Size(specR * 2f, specR * 2f),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
        }

        if (showLabel) {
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
}

/**
 * Compatibility wrapper forwarding to [AnimatedAIOrb].
 */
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
    AnimatedAIOrb(
        state = state,
        audioLevel = audioLevel,
        taskProgress = taskProgress,
        intensity = intensity,
        size = size,
        showLabel = true,
        onClick = onClick,
        modifier = modifier
    )
}
