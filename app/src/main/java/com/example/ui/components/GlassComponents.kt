package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.AutoAwesome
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
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compatibility wrapper delegating to the reusable [GlassCard] component.
 */
@Composable
fun JarvisGlassCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    cornerRadius: Dp = 26.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(
        modifier = modifier,
        highlightBorder = highlightBorder,
        cornerRadius = cornerRadius,
        content = content
    )
}

/**
 * Full-screen Siri-inspired perimeter edge-glow aura reacting smoothly to all 8 core states.
 */
@Composable
fun SiriEdgeGlowFrame(
    coreState: JarvisCoreState,
    intensity: AnimationIntensity,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val effective = rememberEffectiveAnimationIntensity(intensity)
    val targetAlpha = when (coreState) {
        JarvisCoreState.IDLE -> 0f
        JarvisCoreState.ACTIVATING -> 0.96f
        JarvisCoreState.LISTENING -> 0.92f
        JarvisCoreState.THINKING -> 0.88f
        JarvisCoreState.SPEAKING -> 0.94f
        JarvisCoreState.EXECUTING -> 0.82f
        JarvisCoreState.SUCCESS -> 0.72f
        JarvisCoreState.ERROR -> 0.85f
    }
    val glowAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 360),
        label = "siri_edge_alpha"
    )

    val angle = if (effective == AnimationIntensity.LOW || glowAlpha <= 0.01f) {
        45f
    } else {
        val transition = rememberInfiniteTransition(label = "siri_edge_rotation")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when {
                        coreState == JarvisCoreState.THINKING || coreState == JarvisCoreState.ACTIVATING -> 2000
                        effective == AnimationIntensity.BALANCED -> 3400
                        else -> 2400
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "siri_edge_angle"
        ).value
    }

    val primary = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                if (glowAlpha > 0.01f) {
                    val palette = when (coreState) {
                        JarvisCoreState.ERROR -> listOf(errorColor, Color(0xFFA81724), errorColor)
                        JarvisCoreState.SUCCESS -> listOf(Color(0xFFFF8A24), Color(0xFFFFB347), Color.White, Color(0xFFFF3B30))
                        else -> listOf(
                            Color(0xFFFF3B30),
                            Color(0xFFA81724),
                            Color(0xFFFF8A24),
                            Color(0xFFFFB347),
                            Color(0xFFFFFFFF),
                            Color(0xFFFF3B30)
                        )
                    }
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rad = Math.toRadians(angle.toDouble())
                    val dx = (cos(rad) * size.width * 0.62f).toFloat()
                    val dy = (sin(rad) * size.height * 0.62f).toFloat()
                    val brush = Brush.linearGradient(
                        colors = palette.map { it.copy(alpha = glowAlpha) },
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy)
                    )
                    drawRoundRect(
                        brush = brush,
                        cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx()),
                        style = Stroke(width = 16.dp.toPx()),
                        blendMode = BlendMode.Screen
                    )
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
    val accent = MaterialTheme.colorScheme.tertiary
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    accent.copy(alpha = 0.42f)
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
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "Firebase AI Logic live status",
                tint = accent,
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
        border = BorderStroke(1.dp, tint.copy(alpha = 0.48f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}
