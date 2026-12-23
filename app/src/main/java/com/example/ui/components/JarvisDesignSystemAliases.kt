package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ai.ConnectionDiagnostics
import com.example.ai.ConnectionStatus
import com.example.core.JarvisCoreState
import com.example.settings.AnimationIntensity
import com.example.ui.theme.EmeraldMatrix
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisDeepRed
import com.example.ui.theme.JarvisPrimaryOrange
import com.example.ui.theme.JarvisPrimaryRed

/**
 * Named Liquid Glass design-system components matching the JARVIS Red & Orange brand identity.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = GlassCard(
    modifier = modifier,
    highlightBorder = highlightBorder,
    cornerRadius = cornerRadius,
    contentPadding = contentPadding,
    onClick = onClick,
    content = content
)

@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
    content: @Composable RowScope.() -> Unit
) = GlassButton(
    onClick = onClick,
    modifier = modifier,
    primary = primary,
    enabled = enabled,
    testTag = testTag,
    content = content
)

@Composable
fun LiquidGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    testTag: String? = null
) {
    if (primary) {
        RainbowGlowButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            leadingIcon = null,
            enabled = enabled,
            testTag = testTag
        )
    } else {
        LiquidGlassButton(
            onClick = onClick,
            modifier = modifier,
            primary = false,
            enabled = enabled,
            testTag = testTag
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(
            1.dp,
            Brush.sweepGradient(
                0.0f to Color.White.copy(alpha = 0.55f),
                0.25f to color.copy(alpha = 0.45f),
                0.5f to Color.White.copy(alpha = 0.35f),
                0.75f to color.copy(alpha = 0.35f),
                1.0f to Color.White.copy(alpha = 0.55f)
            )
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun LiquidGlassCapsule(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(40.dp),
        color = Color.White.copy(alpha = if (highlighted) 0.14f else 0.08f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.sweepGradient(
                if (highlighted) {
                    listOf(Color.White.copy(alpha = 0.65f), JarvisPrimaryRed.copy(alpha = 0.55f), JarvisPrimaryOrange.copy(alpha = 0.55f), Color.White.copy(alpha = 0.65f))
                } else {
                    listOf(Color.White.copy(alpha = 0.46f), Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent, Color.White.copy(alpha = 0.46f))
                }
            )
        ),
        shadowElevation = if (highlighted) 10.dp else 5.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun AnimatedAssistantOrb(
    state: JarvisCoreState,
    audioLevel: Float = 0f,
    taskProgress: Float = 0f,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    size: Dp = 200.dp,
    showLabel: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) = AnimatedAIOrb(
    state = state,
    audioLevel = audioLevel,
    taskProgress = taskProgress,
    intensity = intensity,
    size = size,
    showLabel = showLabel,
    onClick = onClick,
    modifier = modifier
)

@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: String,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(26.dp),
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(text) },
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}

@Composable
fun GradientIcon(
    icon: ImageVector,
    contentDescription: String?,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(JarvisDeepRed, JarvisPrimaryRed, JarvisPrimaryOrange)
                )
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun VoiceVisualizer(
    isActive: Boolean,
    audioLevel: Float,
    isSpeaking: Boolean = false,
    barCount: Int = 24,
    modifier: Modifier = Modifier
) = VoiceWaveform(
    isActive = isActive,
    audioLevel = audioLevel,
    isSpeaking = isSpeaking,
    barCount = barCount,
    modifier = modifier
)

@Composable
fun TaskProgressCard(
    title: String,
    subtitle: String,
    progress: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    LiquidGlassCard(
        highlightBorder = progress > 0f,
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = JarvisPrimaryOrange
            )
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = JarvisPrimaryRed,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
fun ConnectionStatusCard(
    diagnostics: ConnectionDiagnostics,
    onTestConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHealthy = diagnostics.status == ConnectionStatus.CONNECTED
    val isChecking = diagnostics.status == ConnectionStatus.CHECKING
    val statusColor = when (diagnostics.status) {
        ConnectionStatus.CONNECTED -> EmeraldMatrix
        ConnectionStatus.CHECKING -> JarvisAmber
        ConnectionStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> JarvisPrimaryRed
    }

    LiquidGlassCard(
        highlightBorder = isHealthy,
        modifier = modifier.testTag("ai_connection_status_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                when {
                    isChecking -> CircularProgressIndicator(
                        color = JarvisPrimaryOrange,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    isHealthy -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Connected",
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                    diagnostics.status == ConnectionStatus.UNKNOWN -> Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = "Not checked",
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = diagnostics.status.label,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = "AI Connector • ${diagnostics.status.label}",
                        style = MaterialTheme.typography.titleSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = diagnostics.userMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onTestConnection,
                enabled = !isChecking,
                modifier = Modifier.testTag("test_ai_connection_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Test AI connection",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Model: ${diagnostics.activeModel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            diagnostics.latencyMs?.let { ms ->
                Text(
                    text = "Latency: ${ms}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldMatrix
                )
            }
        }
    }
}
