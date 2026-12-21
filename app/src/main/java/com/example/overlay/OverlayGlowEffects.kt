package com.example.overlay

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.sin

/**
 * Glossy deep-black circular orb with soft billowing electric-blue/cyan nebula rising
 * from its lower interior edge, matching the floating idle assistant orb aesthetic.
 */
@Composable
fun IdleOrbNebulaCanvas(
    audioLevel: Float,
    visualState: OverlayVisualState,
    modifier: Modifier = Modifier
) {
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "orb_audio"
    )
    val transition = rememberInfiniteTransition(label = "orb_idle")
    // Slow, battery-friendly breathing phase when idle
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val radius = (minOf(w, h) / 2f) - 4f

        val circlePath = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(cx - radius, cy - radius, cx + radius, cy + radius))
        }

        // Soft ambient drop glow under the orb
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    OverlayPalette.ElectricBlue.copy(alpha = 0.34f + smoothedAudio * 0.25f),
                    OverlayPalette.Cyan.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(cx, cy + radius * 0.55f),
                radius = radius * 1.15f
            ),
            radius = radius * 1.15f,
            center = Offset(cx, cy + radius * 0.55f)
        )

        clipPath(circlePath) {
            // Deep obsidian glass body
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF0A0C12),
                        0.48f to OverlayPalette.Background,
                        1.0f to Color(0xFF0E1B33)
                    ),
                    startY = cy - radius,
                    endY = cy + radius
                )
            )

            // Secondary drifting deep-blue nebula puff (left-bottom)
            val drift1 = sin(phase) * radius * 0.14f
            val lift1 = (0.04f + smoothedAudio * 0.18f) * radius
            val accentColor = when (visualState) {
                OverlayVisualState.ERROR -> OverlayPalette.ErrorAccent
                OverlayVisualState.WAITING_APPROVAL -> OverlayPalette.ApprovalAccent
                else -> OverlayPalette.ElectricBlue
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = (0.72f * breathe + smoothedAudio * 0.22f).coerceAtMost(0.95f)),
                        accentColor.copy(alpha = 0.26f),
                        Color.Transparent
                    ),
                    center = Offset(cx - radius * 0.22f + drift1, cy + radius * 0.80f - lift1),
                    radius = radius * (0.98f + smoothedAudio * 0.16f)
                ),
                radius = radius * 1.1f,
                center = Offset(cx - radius * 0.22f + drift1, cy + radius * 0.80f - lift1)
            )

            // Drifting cyan plume (right-bottom)
            val drift2 = sin(phase + 1.9f) * radius * 0.16f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OverlayPalette.Cyan.copy(alpha = (0.58f * breathe + smoothedAudio * 0.28f).coerceAtMost(0.92f)),
                        OverlayPalette.Glow.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = Offset(cx + radius * 0.28f + drift2, cy + radius * 0.84f - lift1 * 0.8f),
                    radius = radius * (0.85f + smoothedAudio * 0.15f)
                ),
                radius = radius,
                center = Offset(cx + radius * 0.28f + drift2, cy + radius * 0.84f - lift1 * 0.8f)
            )

            // Soft luminous ice-white horizon crest near the bottom interior
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (0.78f * breathe + smoothedAudio * 0.20f).coerceAtMost(0.96f)),
                        OverlayPalette.Glow.copy(alpha = 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(cx + drift1 * 0.45f, cy + radius * 1.02f - lift1 * 0.6f),
                    radius = radius * (0.62f + smoothedAudio * 0.18f)
                ),
                radius = radius * 0.8f,
                center = Offset(cx + drift1 * 0.45f, cy + radius * 1.02f - lift1 * 0.6f)
            )

            // Top glossy glass meniscus reflection
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                    startY = cy - radius,
                    endY = cy - radius * 0.25f
                ),
                topLeft = Offset(cx - radius * 0.72f, cy - radius * 0.94f),
                size = Size(radius * 1.44f, radius * 0.65f)
            )
        }

        // Subtle rim gradient: glassy dark top fading into crisp cyan-blue bottom edge
        drawCircle(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.22f),
                    0.55f to Color.White.copy(alpha = 0.05f),
                    0.85f to OverlayPalette.Glow.copy(alpha = 0.55f),
                    1.0f to OverlayPalette.Cyan.copy(alpha = 0.92f)
                ),
                startY = cy - radius,
                endY = cy + radius
            ),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.6f)
        )
    }
}

/**
 * Translucent deep-black capsule backdrop with electric-blue, cyan, and soft white
 * lower-edge illumination reactive to real audio levels and assistant states.
 */
@Composable
fun CapsuleAuroraCanvas(
    visualState: OverlayVisualState,
    audioLevel: Float,
    taskProgress: Float,
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 280f),
        label = "capsule_audio"
    )
    val transition = rememberInfiniteTransition(label = "capsule_aurora")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (visualState) {
                    OverlayVisualState.LISTENING, OverlayVisualState.SPEAKING -> 1900
                    OverlayVisualState.THINKING -> 2200
                    OverlayVisualState.EXECUTING -> 2800
                    else -> 4800
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val sweepX by transition.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "thinking_sweep"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = h / 2f

        val pillPath = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = 0f,
                    top = 0f,
                    right = w,
                    bottom = h,
                    cornerRadius = CornerRadius(corner, corner)
                )
            )
        }

        val primaryGlow = when (visualState) {
            OverlayVisualState.ERROR -> OverlayPalette.ErrorAccent
            OverlayVisualState.WAITING_APPROVAL -> OverlayPalette.ApprovalAccent
            else -> OverlayPalette.ElectricBlue
        }
        val secondaryGlow = when (visualState) {
            OverlayVisualState.ERROR -> Color(0xFFFF9AB0)
            OverlayVisualState.WAITING_APPROVAL -> Color(0xFFFFD27D)
            else -> OverlayPalette.Cyan
        }

        clipPath(pillPath) {
            // Deep black translucent glass body
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to OverlayPalette.Background.copy(alpha = 0.94f),
                        0.55f to OverlayPalette.MainSurface.copy(alpha = 0.93f),
                        1.0f to OverlayPalette.Background.copy(alpha = 0.97f)
                    )
                )
            )

            // Bottom base wash strength depends on state & real audio level
            val baseIntensity = when {
                compactMode -> 0.36f + smoothedAudio * 0.28f
                visualState == OverlayVisualState.LISTENING -> 0.62f + smoothedAudio * 0.34f
                visualState == OverlayVisualState.SPEAKING -> 0.58f + smoothedAudio * 0.32f
                visualState == OverlayVisualState.THINKING -> 0.68f
                visualState == OverlayVisualState.EXECUTING -> 0.58f
                visualState == OverlayVisualState.WAITING_APPROVAL -> 0.52f
                visualState == OverlayVisualState.ERROR -> 0.48f
                else -> 0.46f
            }

            // Wide soft bottom electric-blue glow fading smoothly upward
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.32f to Color.Transparent,
                        0.68f to primaryGlow.copy(alpha = baseIntensity * 0.34f),
                        0.88f to primaryGlow.copy(alpha = baseIntensity * 0.78f),
                        1.0f to secondaryGlow.copy(alpha = baseIntensity * 0.90f)
                    )
                )
            )

            // Flowing layered cyan/blue/white wave crest along lower edge
            if (!compactMode || smoothedAudio > 0.08f || visualState != OverlayVisualState.IDLE) {
                val waveHeightBase = when (visualState) {
                    OverlayVisualState.LISTENING, OverlayVisualState.SPEAKING ->
                        h * (0.24f + smoothedAudio * 0.30f)
                    OverlayVisualState.THINKING -> h * 0.28f
                    OverlayVisualState.EXECUTING -> h * 0.22f
                    else -> h * 0.20f
                }

                // Back electric blue wave
                val backWave = Path().apply {
                    moveTo(0f, h)
                    val steps = 28
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = t * w
                        val env = sin(t * PI).toFloat()
                        val amp = waveHeightBase * (0.65f + 0.35f * sin(t * 7f + wavePhase))
                        val y = h - amp * (0.45f + 0.55f * env)
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = backWave,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = 0.05f),
                            primaryGlow.copy(alpha = 0.58f * baseIntensity),
                            secondaryGlow.copy(alpha = 0.85f * baseIntensity)
                        ),
                        startY = h - waveHeightBase,
                        endY = h
                    )
                )

                // Front crisp cyan-white harmonic wave
                val frontWave = Path().apply {
                    moveTo(0f, h)
                    val steps = 28
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = t * w
                        val env = sin(t * PI).toFloat()
                        val ripple = 0.5f + 0.5f * sin(t * 10f - wavePhase * 1.35f)
                        val amp = (waveHeightBase * 0.62f) * (0.55f + 0.45f * ripple)
                        val y = h - amp * (0.35f + 0.65f * env)
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = frontWave,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OverlayPalette.Glow.copy(alpha = 0.48f * baseIntensity),
                            Color.White.copy(alpha = 0.72f * baseIntensity)
                        ),
                        startY = h - waveHeightBase * 0.7f,
                        endY = h
                    )
                )
            }

            // Thinking sweeping luminous beam across lower rim
            if (visualState == OverlayVisualState.THINKING) {
                val centerPx = sweepX * w
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OverlayPalette.Cyan.copy(alpha = 0.85f),
                            Color.White.copy(alpha = 0.92f),
                            OverlayPalette.ElectricBlue.copy(alpha = 0.75f),
                            Color.Transparent
                        ),
                        startX = centerPx - w * 0.28f,
                        endX = centerPx + w * 0.28f
                    ),
                    topLeft = Offset(0f, h * 0.58f),
                    size = Size(w, h * 0.42f)
                )
            }

            // Subtle rising light particles while actively listening or speaking
            if (visualState == OverlayVisualState.LISTENING || visualState == OverlayVisualState.SPEAKING) {
                val count = 10
                for (i in 0 until count) {
                    val norm = (i + 0.5f) / count
                    val x = norm * w + sin(wavePhase + i * 1.7f) * 14f
                    val drift = ((wavePhase / (2f * PI.toFloat())) + i * 0.19f) % 1f
                    val y = h - 6f - drift * (h * (0.45f + smoothedAudio * 0.35f))
                    val alpha = (1f - drift) * (0.35f + smoothedAudio * 0.55f)
                    drawCircle(
                        color = if (i % 2 == 0) Color.White.copy(alpha = alpha)
                        else OverlayPalette.Cyan.copy(alpha = alpha),
                        radius = 1.6f + smoothedAudio * 2.1f,
                        center = Offset(x, y)
                    )
                }
            }

            // Executing subtle luminous bottom progress bar
            if (visualState == OverlayVisualState.EXECUTING && taskProgress > 0f) {
                val progressW = (w * taskProgress.coerceIn(0.04f, 1f))
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(OverlayPalette.ElectricBlue, OverlayPalette.Cyan, Color.White)
                    ),
                    start = Offset(corner * 0.6f, h - 3f),
                    end = Offset(progressW.coerceAtLeast(corner * 0.7f), h - 3f),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
            }

            // Crisp thin top glass highlight
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.22f),
                        Color.Transparent
                    )
                ),
                start = Offset(corner, 1f),
                end = Offset(w - corner, 1f),
                strokeWidth = 1.2f
            )
        }

        // Outer capsule rim: faint white top fading into vivid cyan-blue bottom edge
        drawPath(
            path = pillPath,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.20f),
                    0.48f to Color.White.copy(alpha = 0.08f),
                    0.82f to primaryGlow.copy(alpha = 0.65f),
                    1.0f to secondaryGlow.copy(alpha = if (compactMode) 0.55f else 0.95f)
                )
            ),
            style = Stroke(width = if (compactMode) 1.4f else 2.0f)
        )
    }
}
