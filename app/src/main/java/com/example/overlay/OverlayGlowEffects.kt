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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Glossy deep-black circular preview orb with electric-blue/cyan nebula glow.
 * Retained for setup preview while the active floating overlay uses the compact capsule.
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
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val radius = (minOf(w, h) / 2f) - 4f

        val circlePath = Path().apply {
            addOval(Rect(cx - radius, cy - radius, cx + radius, cy + radius))
        }

        clipPath(circlePath) {
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to OverlayPalette.Background,
                        0.55f to OverlayPalette.Capsule,
                        1.0f to Color(0xFF0D213F)
                    ),
                    startY = cy - radius,
                    endY = cy + radius
                )
            )
            val drift = sin(phase) * radius * 0.14f
            val lift = (0.06f + smoothedAudio * 0.18f) * radius
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OverlayPalette.PrimaryBlue.copy(alpha = 0.78f),
                        OverlayPalette.Cyan.copy(alpha = 0.34f),
                        Color.Transparent
                    ),
                    center = Offset(cx + drift, cy + radius * 0.85f - lift),
                    radius = radius * 1.05f
                ),
                radius = radius * 1.1f,
                center = Offset(cx + drift, cy + radius * 0.85f - lift)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f),
                        OverlayPalette.Cyan.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(cx - drift * 0.5f, cy + radius * 1.02f - lift * 0.5f),
                    radius = radius * 0.58f
                ),
                radius = radius * 0.7f,
                center = Offset(cx - drift * 0.5f, cy + radius * 1.02f - lift * 0.5f)
            )
        }
        drawCircle(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.22f),
                    0.6f to OverlayPalette.PrimaryBlue.copy(alpha = 0.30f),
                    1.0f to OverlayPalette.Cyan.copy(alpha = 0.90f)
                )
            ),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.6f)
        )
    }
}

/**
 * 3D liquid-glass floating capsule surface matching the compact Gemini-inspired proportions:
 * deep black (#080B12) and translucent charcoal (#111722), thin blue border (#168CFF),
 * top specular reflection, and animated cyan (#36D5FF) light along the lower edge.
 */
@Composable
fun CapsuleAuroraCanvas(
    visualState: OverlayVisualState,
    audioLevel: Float,
    taskProgress: Float,
    compactMode: Boolean = false,
    cornerRadiusDp: Float = 40f,
    modifier: Modifier = Modifier
) {
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 280f),
        label = "capsule_audio"
    )
    val transition = rememberInfiniteTransition(label = "capsule_aurora")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (visualState) {
                    OverlayVisualState.LISTENING, OverlayVisualState.SPEAKING -> 1850
                    OverlayVisualState.THINKING -> 2000
                    OverlayVisualState.EXECUTING -> 2600
                    else -> 5400
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val sweepX by transition.animateFloat(
        initialValue = -0.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "thinking_sweep"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cornerPx = minOf(cornerRadiusDp.dp.toPx(), minOf(w, h) / 2f)

        val pillPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = w,
                    bottom = h,
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )
        }

        val primaryColor = when (visualState) {
            OverlayVisualState.ERROR -> OverlayPalette.ErrorAccent
            OverlayVisualState.WAITING_APPROVAL -> OverlayPalette.ApprovalAccent
            else -> OverlayPalette.PrimaryBlue
        }
        val secondaryColor = when (visualState) {
            OverlayVisualState.ERROR -> Color(0xFFFF9AB0)
            OverlayVisualState.WAITING_APPROVAL -> Color(0xFFFFD27D)
            else -> OverlayPalette.Cyan
        }

        clipPath(pillPath) {
            // Multi-layer 3D translucent glass base
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xEE182132),
                        0.28f to OverlayPalette.Capsule.copy(alpha = 0.94f),
                        0.72f to OverlayPalette.Background.copy(alpha = 0.95f),
                        1.0f to Color(0xF50B1322)
                    )
                )
            )

            // Subtle upper meniscus glass reflection
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                    startY = 0f,
                    endY = h * 0.42f
                ),
                topLeft = Offset(w * 0.06f, -h * 0.24f),
                size = Size(w * 0.88f, h * 0.62f)
            )

            // Reactive lower-edge glow strength
            val baseIntensity = when {
                visualState == OverlayVisualState.LISTENING -> 0.56f + smoothedAudio * 0.42f
                visualState == OverlayVisualState.SPEAKING -> 0.52f + smoothedAudio * 0.40f
                visualState == OverlayVisualState.THINKING -> 0.72f
                visualState == OverlayVisualState.EXECUTING -> 0.58f
                visualState == OverlayVisualState.WAITING_APPROVAL -> 0.58f
                visualState == OverlayVisualState.ERROR -> 0.54f
                compactMode -> 0.44f
                else -> 0.48f
            }

            // Wide soft ambient blue glow rising from bottom edge
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.46f to Color.Transparent,
                        0.76f to primaryColor.copy(alpha = baseIntensity * 0.30f),
                        0.92f to primaryColor.copy(alpha = baseIntensity * 0.68f),
                        1.0f to secondaryColor.copy(alpha = baseIntensity * 0.86f)
                    )
                )
            )

            // Drifting cyan light pool along the bottom rim
            val driftCenterX = w * (0.5f + 0.22f * sin(wavePhase))
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondaryColor.copy(alpha = baseIntensity * 0.52f),
                        primaryColor.copy(alpha = baseIntensity * 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(driftCenterX, h + h * 0.08f),
                    radius = w * 0.45f
                ),
                topLeft = Offset(driftCenterX - w * 0.45f, h * 0.56f),
                size = Size(w * 0.90f, h * 0.72f)
            )

            // Thinking horizontal sweeping beam
            if (visualState == OverlayVisualState.THINKING) {
                val centerPx = sweepX * w
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OverlayPalette.PrimaryBlue.copy(alpha = 0.75f),
                            OverlayPalette.Cyan.copy(alpha = 0.92f),
                            Color.White.copy(alpha = 0.88f),
                            OverlayPalette.PrimaryBlue.copy(alpha = 0.70f),
                            Color.Transparent
                        ),
                        startX = centerPx - w * 0.28f,
                        endX = centerPx + w * 0.28f
                    ),
                    topLeft = Offset(0f, h - 10f),
                    size = Size(w, 12f)
                )
            }

            // Active multi-step task bottom progress bar
            if (visualState == OverlayVisualState.EXECUTING && taskProgress > 0f) {
                val progressEnd = (w * taskProgress.coerceIn(0.05f, 1f)).coerceAtLeast(cornerPx * 0.5f)
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(OverlayPalette.PrimaryBlue, OverlayPalette.Cyan, Color.White)
                    ),
                    start = Offset(cornerPx * 0.45f, h - 2.5f),
                    end = Offset(progressEnd.coerceAtMost(w - cornerPx * 0.45f), h - 2.5f),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
            }

            // Thin upper specular hairline
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.28f),
                        Color.Transparent
                    )
                ),
                start = Offset(cornerPx, 1f),
                end = Offset(w - cornerPx, 1f),
                strokeWidth = 1.2f
            )
        }

        // Thin blue-to-cyan outer glass rim
        drawPath(
            path = pillPath,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.22f),
                    0.45f to OverlayPalette.PrimaryBlue.copy(alpha = 0.28f),
                    0.82f to primaryColor.copy(alpha = 0.68f),
                    1.0f to secondaryColor.copy(alpha = 0.96f)
                )
            ),
            style = Stroke(width = 1.8f)
        )
    }
}

/**
 * Genuine audio-reactive visualizer for Listening (bars) and Speaking (dual wave ribbon).
 * Strictly driven by real microphone RMS or neural TTS PCM audio levels — no fake random bounce.
 */
@Composable
fun RealAudioVisualizer(
    visualState: OverlayVisualState,
    micAudioLevel: Float,
    ttsAudioLevel: Float,
    isSystemTtsSpeaking: Boolean,
    modifier: Modifier = Modifier
) {
    val activeLevel = when (visualState) {
        OverlayVisualState.LISTENING -> micAudioLevel.coerceIn(0f, 1f)
        OverlayVisualState.SPEAKING -> ttsAudioLevel.coerceIn(0f, 1f)
        else -> 0f
    }
    val smoothed by animateFloatAsState(
        targetValue = activeLevel,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 320f),
        label = "viz_level"
    )
    val transition = rememberInfiniteTransition(label = "viz_phase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "viz_wave"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f

        when (visualState) {
            OverlayVisualState.LISTENING -> {
                // Symmetric 9-bar waveform strictly scaled by real micAudioLevel
                val barCount = 9
                val totalSpacing = w * 0.68f
                val step = totalSpacing / (barCount - 1)
                val startX = (w - totalSpacing) / 2f
                val maxBarHalf = (h * 0.44f).coerceAtLeast(4f)
                val minBarHalf = 2.5f

                for (i in 0 until barCount) {
                    val centerDist = abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
                    val envelope = 1f - centerDist * 0.62f
                    // Gentle phase modulation only when real microphone audio is present
                    val modulation = if (smoothed > 0.02f) {
                        0.72f + 0.28f * sin(phase * 1.4f + i * 0.85f)
                    } else {
                        1f
                    }
                    val barHalf = minBarHalf + (maxBarHalf - minBarHalf) * smoothed * envelope * modulation
                    val x = startX + i * step
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(OverlayPalette.Cyan, Color.White, OverlayPalette.PrimaryBlue),
                            startY = cy - barHalf,
                            endY = cy + barHalf
                        ),
                        start = Offset(x, cy - barHalf),
                        end = Offset(x, cy + barHalf),
                        strokeWidth = 4.5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            OverlayVisualState.SPEAKING -> {
                if (isSystemTtsSpeaking && smoothed <= 0.02f) {
                    // System TTS does not expose raw PCM samples: show an honest subtle speaking pulse line
                    val pulseW = w * 0.44f + (w * 0.16f) * (0.5f + 0.5f * sin(phase))
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, OverlayPalette.PrimaryBlue, OverlayPalette.Cyan, Color.White, OverlayPalette.Cyan, OverlayPalette.PrimaryBlue, Color.Transparent)
                        ),
                        start = Offset((w - pulseW) / 2f, cy),
                        end = Offset((w + pulseW) / 2f, cy),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                } else {
                    // Dual flowing wave ribbon driven by real neural TTS audio level
                    val amp = (h * 0.06f) + (h * 0.36f) * smoothed
                    val steps = 32
                    val path1 = Path()
                    val path2 = Path()
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = t * w
                        val env = sin(t * PI).toFloat()
                        val y1 = cy - sin(t * 9f + phase) * amp * env
                        val y2 = cy + sin(t * 7f - phase * 1.2f) * amp * 0.72f * env
                        if (i == 0) {
                            path1.moveTo(x, y1)
                            path2.moveTo(x, y2)
                        } else {
                            path1.lineTo(x, y1)
                            path2.lineTo(x, y2)
                        }
                    }
                    drawPath(
                        path = path2,
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, OverlayPalette.PrimaryBlue, OverlayPalette.Cyan, Color.Transparent)
                        ),
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = path1,
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, OverlayPalette.Cyan, Color.White, OverlayPalette.Cyan, Color.Transparent)
                        ),
                        style = Stroke(width = 3.6f, cap = StrokeCap.Round)
                    )
                }
            }

            OverlayVisualState.THINKING -> {
                val trackW = w * 0.62f
                val startX = (w - trackW) / 2f
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(startX, cy),
                    end = Offset(startX + trackW, cy),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
                val segW = trackW * 0.34f
                val offsetNorm = 0.5f + 0.5f * sin(phase)
                val segStart = startX + offsetNorm * (trackW - segW)
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(OverlayPalette.PrimaryBlue, OverlayPalette.Cyan, Color.White)
                    ),
                    start = Offset(segStart, cy),
                    end = Offset(segStart + segW, cy),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
            }

            else -> {
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, OverlayPalette.PrimaryBlue.copy(alpha = 0.55f), OverlayPalette.Cyan.copy(alpha = 0.65f), OverlayPalette.PrimaryBlue.copy(alpha = 0.55f), Color.Transparent)
                    ),
                    start = Offset(w * 0.18f, cy),
                    end = Offset(w * 0.82f, cy),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
