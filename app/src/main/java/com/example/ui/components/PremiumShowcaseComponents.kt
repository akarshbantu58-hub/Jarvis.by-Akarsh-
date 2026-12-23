package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settings.AnimationIntensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val RainbowSpectrum = listOf(
    Color(0xFFFFD166), // Warm gold
    Color(0xFFFF7B54), // Amber-coral
    Color(0xFFFF4D8D), // Neon magenta
    Color(0xFFB57BFF), // Violet
    Color(0xFF4CC9F0), // Cyan
    Color(0xFF60A5FA), // Electric blue
    Color(0xFF6EE7B7), // Mint emerald
    Color(0xFFFFFFFF), // Specular white glint
    Color(0xFFFFD166)  // Loop seamlessly
)

private val LiquidMetalSpectrum = listOf(
    Color(0xFF1A1C22),
    Color(0xFFFFFFFF), // Mirror chrome flash
    Color(0xFFB8C0CC),
    Color(0xFF2B2F38),
    Color(0xFF67D8FF), // Subtle chromatic cyan dispersion
    Color(0xFF1C1F26),
    Color(0xFFF3F4F6), // Bright silver arc
    Color(0xFFFF9F43), // Subtle warm amber dispersion
    Color(0xFF23262E),
    Color(0xFFE5E7EB),
    Color(0xFF1A1C22)
)

/**
 * Obsidian black pill button with an animated chromatic rainbow neon rim and outer bloom halo,
 * inspired by the Rainbow Glow "Think with AI" button reference.
 */
@Composable
fun RainbowGlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = Icons.Rounded.AutoAwesome,
    enabled: Boolean = true,
    cornerRadius: Dp = 18.dp,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    testTag: String? = null
) {
    val effective = rememberEffectiveAnimationIntensity(intensity)
    val rotation = if (effective == AnimationIntensity.LOW || !enabled) {
        28f
    } else {
        rememberInfiniteTransition(label = "rainbow_glow_btn").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rainbow_glow_rot"
        ).value
    }

    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 50.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cr = cornerRadius.toPx()
            val inset = 2.dp.toPx()
            val rectSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)

            rotate(degrees = rotation, pivot = center) {
                val brush = Brush.sweepGradient(colors = RainbowSpectrum, center = center)
                if (enabled) {
                    // Wide soft chromatic halo
                    drawRoundRect(
                        brush = brush,
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 11.dp.toPx()),
                        alpha = 0.24f
                    )
                    // Mid diffused neon glow
                    drawRoundRect(
                        brush = brush,
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 5.dp.toPx()),
                        alpha = 0.48f
                    )
                    // Crisp inner chromatic edge
                    drawRoundRect(
                        brush = brush,
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 1.6.dp.toPx()),
                        alpha = 0.96f
                    )
                } else {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }

            // Pure obsidian fill inside the rainbow edge
            val innerInset = 2.5.dp.toPx()
            val innerRadius = (cr - 2.dp.toPx()).coerceAtLeast(4f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF121319),
                        Color(0xFF07080B),
                        Color(0xFF090A0F)
                    ),
                    startY = innerInset,
                    endY = size.height - innerInset
                ),
                topLeft = Offset(innerInset, innerInset),
                size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                cornerRadius = CornerRadius(innerRadius, innerRadius)
            )

            // Subtle upper glass specular sheen
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.12f), Color.Transparent),
                    startY = innerInset,
                    endY = size.height * 0.46f
                ),
                topLeft = Offset(innerInset + 1.dp.toPx(), innerInset + 1.dp.toPx()),
                size = Size(size.width - (innerInset + 1.dp.toPx()) * 2f, size.height * 0.42f),
                cornerRadius = CornerRadius(innerRadius, innerRadius)
            )
        }

        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) Color(0xFFE7DAFF) else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.42f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glossy obsidian circular send button framed by a liquid-chrome metallic bezel
 * with subtle chromatic amber/cyan dispersion hotspots.
 */
@Composable
fun LiquidMetalSendButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    icon: ImageVector = Icons.Rounded.ArrowUpward,
    contentDescriptionLabel: String = "Send message",
    testTag: String? = null
) {
    val rotation = rememberInfiniteTransition(label = "liquid_metal_btn").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (enabled) 6200 else 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liquid_metal_rot"
    ).value

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(CircleShape)
            .semantics { contentDescription = contentDescriptionLabel }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.28f)),
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = minOf(this.size.width, this.size.height) / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val bezelWidth = (r * 0.14f).coerceAtLeast(2.8.dp.toPx())

            // Outer recessed metallic drop shadow rim
            drawCircle(
                color = Color(0xFF050608),
                radius = r,
                center = center
            )

            // Rotating liquid-metal chrome ring with dispersion flares
            rotate(degrees = rotation, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(colors = LiquidMetalSpectrum, center = center),
                    radius = r - bezelWidth * 0.52f,
                    center = center,
                    style = Stroke(width = bezelWidth),
                    alpha = if (enabled) 1f else 0.45f
                )
            }

            // Inner obsidian mirror dome
            val innerR = r - bezelWidth * 1.02f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1E2028),
                        Color(0xFF090A0D),
                        Color(0xFF030406)
                    ),
                    center = Offset(center.x, center.y - innerR * 0.28f),
                    radius = innerR * 1.25f
                ),
                radius = innerR,
                center = center
            )

            // Crisp micro inner glass rim
            drawCircle(
                color = Color.White.copy(alpha = if (enabled) 0.22f else 0.08f),
                radius = innerR - 0.6.dp.toPx(),
                center = center,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }

        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) Color.White else Color(0xFF7B808A),
            modifier = Modifier.size((size.value * 0.44f).dp.coerceIn(18.dp, 24.dp))
        )
    }
}

private data class SparkRay(
    val angleRad: Float,
    val innerFraction: Float,
    val outerFraction: Float,
    val dotOffset: Float,
    val widthFactor: Float,
    val phaseOffset: Float,
    val isDotOnly: Boolean
)

/**
 * Dense bioluminescent white-ice radial spark/starburst particle orb inspired by the
 * "Agent Animation / Calculating..." reference.
 */
@Composable
fun AgentSparkOrb(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    active: Boolean = true,
    tintColor: Color = Color(0xFFD6E9FF)
) {
    val rays = remember {
        val list = mutableListOf<SparkRay>()
        var seed = 1337L
        fun nextFloat(): Float {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            return ((seed ushr 33).toFloat() / Int.MAX_VALUE.toFloat()).coerceIn(0f, 1f)
        }
        val count = 112
        for (i in 0 until count) {
            val baseAngle = (i.toFloat() / count) * (PI * 2f).toFloat()
            val jitter = (nextFloat() - 0.5f) * 0.09f
            list.add(
                SparkRay(
                    angleRad = baseAngle + jitter,
                    innerFraction = 0.14f + nextFloat() * 0.24f,
                    outerFraction = 0.44f + nextFloat() * 0.48f,
                    dotOffset = 0.52f + nextFloat() * 0.44f,
                    widthFactor = 0.7f + nextFloat() * 1.4f,
                    phaseOffset = nextFloat() * (PI * 2f).toFloat(),
                    isDotOnly = (i % 4 == 0)
                )
            )
        }
        list
    }

    val transition = rememberInfiniteTransition(label = "agent_spark_orb")
    val spin = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 9500 else 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spark_spin"
    ).value

    val pulse = transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 1350 else 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "spark_pulse"
    ).value

    val shimmer = transition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2f).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 1800 else 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spark_shimmer"
    ).value

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = if (active) "AI agent processing" else "AI agent ready" }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val maxR = minOf(this.size.width, this.size.height) / 2f

        // Soft cool bioluminescent outer halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (active) 0.34f else 0.16f),
                    tintColor.copy(alpha = if (active) 0.22f else 0.08f),
                    Color.Transparent
                ),
                center = center,
                radius = maxR * 1.08f * pulse
            ),
            radius = maxR * 1.08f * pulse,
            center = center
        )

        // Radiating starburst streaks & floating spark particles
        rotate(degrees = spin, pivot = center) {
            rays.forEach { ray ->
                val wave = 0.55f + 0.45f * sin(shimmer + ray.phaseOffset)
                val alpha = (if (active) 0.92f else 0.48f) * wave
                val cosA = cos(ray.angleRad)
                val sinA = sin(ray.angleRad)

                if (!ray.isDotOnly) {
                    val startR = maxR * ray.innerFraction
                    val endR = maxR * ray.outerFraction * (0.90f + 0.14f * wave)
                    drawLine(
                        color = if (wave > 0.78f) Color.White else tintColor,
                        start = Offset(center.x + cosA * startR, center.y + sinA * startR),
                        end = Offset(center.x + cosA * endR, center.y + sinA * endR),
                        strokeWidth = (1.1f * ray.widthFactor * (maxR / 44f)).coerceIn(0.8f, 3.2f),
                        cap = StrokeCap.Round,
                        alpha = alpha
                    )
                }

                // Detached glittering tip particle
                val dotR = maxR * ray.dotOffset * (0.94f + 0.08f * wave)
                drawCircle(
                    color = Color.White,
                    radius = (1.3f * ray.widthFactor * (maxR / 48f)).coerceIn(0.8f, 2.8f),
                    center = Offset(center.x + cosA * dotR, center.y + sinA * dotR),
                    alpha = (alpha * 0.95f).coerceIn(0f, 1f)
                )
            }
        }

        // Blazing incandescent white core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White,
                    Color.White.copy(alpha = 0.94f),
                    tintColor.copy(alpha = 0.52f),
                    Color.Transparent
                ),
                center = center,
                radius = maxR * 0.42f * pulse
            ),
            radius = maxR * 0.42f * pulse,
            center = center
        )
    }
}

/**
 * Compact horizontal row pairing [AgentSparkOrb] with calm translucent status text ("Calculating...").
 */
@Composable
fun AgentStatusRow(
    label: String,
    modifier: Modifier = Modifier,
    orbSize: Dp = 44.dp,
    active: Boolean = true
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0A0B0F).copy(alpha = 0.84f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AgentSparkOrb(size = orbSize, active = active)
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.1.sp
            ),
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
