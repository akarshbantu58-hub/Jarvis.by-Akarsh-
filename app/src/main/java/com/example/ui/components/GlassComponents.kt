package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.JarvisCoreState
import com.example.settings.AnimationIntensity

/**
 * Apple Liquid Glass surface with multi-layered frosted depth,
 * specular top-edge light catch, and smooth rounded squircle corners.
 */
@Composable
fun JarvisGlassCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    cornerRadius: Dp = 26.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val borderBrush = if (highlightBorder) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.45f),
                accent.copy(alpha = 0.72f),
                Color(0xFFA855F7).copy(alpha = 0.50f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.06f),
                accent.copy(alpha = 0.16f)
            )
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.66f),
        border = BorderStroke(1.dp, borderBrush),
        tonalElevation = 0.dp,
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.09f),
                            accent.copy(alpha = 0.03f),
                            Color.Transparent
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(content = content)
        }
    }
}

/**
 * Full-screen Apple Intelligence / Siri perimeter glowing aura frame.
 * Animates a rotating iridescent spectrum along the screen bezel whenever
 * JARVIS is listening, thinking, speaking, or executing.
 */
@Composable
fun SiriEdgeGlowFrame(
    coreState: JarvisCoreState,
    intensity: AnimationIntensity,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isActive = coreState != JarvisCoreState.IDLE
    val glowAlpha by animateFloatAsState(
        targetValue = if (isActive) 0.92f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "siri_edge_alpha"
    )

    val transition = rememberInfiniteTransition(label = "siri_edge_rotation")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (intensity) {
                    AnimationIntensity.LOW -> 6000
                    AnimationIntensity.BALANCED -> 3400
                    AnimationIntensity.HIGH -> 2200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "siri_edge_angle"
    )

    val primary = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                if (glowAlpha > 0.01f) {
                    val palette = if (coreState == JarvisCoreState.ERROR) {
                        listOf(errorColor, Color(0xFFFF7043), errorColor)
                    } else {
                        listOf(
                            primary,
                            Color(0xFF38BDF8),
                            Color(0xFF6366F1),
                            Color(0xFFA855F7),
                            Color(0xFFEC4899),
                            primary
                        )
                    }
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rad = Math.toRadians(angle.toDouble())
                    val dx = (kotlin.math.cos(rad) * size.width * 0.6f).toFloat()
                    val dy = (kotlin.math.sin(rad) * size.height * 0.6f).toFloat()
                    val brush = Brush.linearGradient(
                        colors = palette.map { it.copy(alpha = glowAlpha) },
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy)
                    )
                    // Soft outer glow stroke
                    drawRoundRect(
                        brush = brush,
                        cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx()),
                        style = Stroke(width = 14.dp.toPx()),
                        blendMode = BlendMode.Screen
                    )
                    // Crisp inner luminous bezel
                    drawRoundRect(
                        brush = brush,
                        cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx()),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
            }
    ) {
        content()
    }
}

@Composable
fun FirebaseNoticeBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.22f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Firebase AI status notice",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.firebase_notice_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val tint = if (active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}
