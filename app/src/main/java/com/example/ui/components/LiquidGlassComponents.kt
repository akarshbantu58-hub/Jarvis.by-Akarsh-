package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.settings.AnimationIntensity
import kotlin.math.abs
import kotlin.math.sin

/**
 * Runtime motion/quality budget helper that honors Android's reduced-motion
 * accessibility setting and scales heavy glow effects down on <= 4 GB RAM devices.
 */
@Composable
fun rememberEffectiveAnimationIntensity(requested: AnimationIntensity): AnimationIntensity {
    val context = LocalContext.current
    return remember(context, requested) {
        val animScale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        if (animScale <= 0.05f) {
            AnimationIntensity.LOW
        } else {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalRamGb = memInfo.totalMem / (1024f * 1024f * 1024f)
            if (totalRamGb in 0.5f..4.3f && requested == AnimationIntensity.HIGH) {
                AnimationIntensity.BALANCED
            } else {
                requested
            }
        }
    }
}

/**
 * Ambient deep-space nebula backdrop for JARVIS Liquid Glass screens.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    content: @Composable () -> Unit
) {
    val effective = rememberEffectiveAnimationIntensity(intensity)
    val accent = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface

    val drift = if (effective == AnimationIntensity.LOW) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "glass_backdrop_drift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(14000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "backdrop_drift_val"
        ).value
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        bg,
                        surface.copy(alpha = 0.86f),
                        bg
                    )
                )
            )

            // Soft primary red ambient upper bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.24f + drift * 0.16f), h * 0.14f),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = Offset(w * (0.24f + drift * 0.16f), h * 0.14f)
            )

            // Soft solar orange/amber bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF8A24).copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.80f - drift * 0.14f), h * 0.30f),
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = Offset(w * (0.80f - drift * 0.14f), h * 0.30f)
            )

            // Subtle deep crimson bottom horizon depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFA81724).copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.50f, h * 0.94f),
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = Offset(w * 0.50f, h * 0.94f)
            )
        }
        content()
    }
}

/**
 * Core Apple-inspired Liquid Glass card with translucent frosted depth,
 * specular top highlight, iridescent optional accent rim, and realistic shadow.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    cornerRadius: Dp = 26.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val borderBrush = if (highlightBorder) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f),
                accent.copy(alpha = 0.78f),
                Color(0xFFFF8A24).copy(alpha = 0.55f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.06f),
                accent.copy(alpha = 0.18f)
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(RoundedCornerShape(cornerRadius)).clickable(onClick = onClick)
                else Modifier
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, borderBrush),
        tonalElevation = 0.dp,
        shadowElevation = if (highlightBorder) 14.dp else 8.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.11f),
                            accent.copy(alpha = 0.04f),
                            Color.Transparent
                        )
                    )
                )
                .padding(contentPadding)
        ) {
            Column(content = content)
        }
    }
}

/**
 * Translucent Liquid Glass pill button with luminous specular border.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    testTag: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val bgBrush = when {
        !enabled -> Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            )
        )
        primary -> Brush.horizontalGradient(
            listOf(
                Color(0xFFA81724).copy(alpha = 0.95f),
                accent.copy(alpha = 0.95f),
                Color(0xFFFF8A24).copy(alpha = 0.92f)
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
            )
        )
    }
    val borderBrush = if (primary) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.60f), accent.copy(alpha = 0.70f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.28f), accent.copy(alpha = 0.22f)))
    }

    Surface(
        modifier = modifier
            .height(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderBrush),
        shadowElevation = if (primary && enabled) 10.dp else 4.dp
    ) {
        Row(
            modifier = Modifier
                .background(bgBrush)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Navigation item descriptor for [GlassNavigationBar].
 */
data class GlassNavDestination(
    val id: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating translucent capsule navigation bar styled in Liquid Glass.
 */
@Composable
fun GlassNavigationBar(
    items: List<GlassNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(34.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.32f),
                        accent.copy(alpha = 0.34f),
                        Color(0xFFFF8A24).copy(alpha = 0.28f)
                    )
                )
            ),
            shadowElevation = 16.dp
        ) {
            Box {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .blur(18.dp)
                            .background(Color.White.copy(alpha = 0.04f))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = item.id == selectedId
                        val tint by animateColorAsState(
                            targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(220),
                            label = "nav_tint_${item.id}"
                        )
                        val pillAlpha by animateFloatAsState(
                            targetValue = if (selected) 0.18f else 0f,
                            animationSpec = tween(220),
                            label = "nav_pill_${item.id}"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = pillAlpha * 0.45f),
                                            accent.copy(alpha = pillAlpha)
                                        )
                                    )
                                )
                                .clickable { onSelect(item.id) }
                                .semantics { contentDescription = item.label },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable Liquid Glass toggle switch with smooth spring thumb animation
 * and 48.dp minimum accessible touch target.
 */
@Composable
fun GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescriptionLabel: String = "Toggle",
    testTag: String? = null
) {
    val accent = MaterialTheme.colorScheme.primary
    val trackColor by animateColorAsState(
        targetValue = if (checked) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f),
        animationSpec = tween(220),
        label = "glass_toggle_track"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
        animationSpec = tween(220),
        label = "glass_toggle_border"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "glass_toggle_thumb"
    )

    Box(
        modifier = modifier
            .size(width = 56.dp, height = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { contentDescription = contentDescriptionLabel }
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(width = 52.dp, height = 30.dp),
            shape = RoundedCornerShape(50),
            color = trackColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .offset(x = thumbOffset)
                        .align(Alignment.CenterStart)
                        .size(24.dp),
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 4.dp
                ) {}
            }
        }
    }
}

/**
 * Translucent Liquid Glass text input field with specular rim.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    testTag: String? = null
) {
    val accent = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.54f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    accent.copy(alpha = 0.28f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = hintColor,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(6.dp))
                trailingIcon()
            }
        }
    }
}

/**
 * Grouped settings panel with Liquid Glass framing and header title.
 */
@Composable
fun GlassSettingsPanel(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(modifier = modifier, highlightBorder = highlightBorder) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}

/**
 * Translucent Material 3 bottom sheet styled in Liquid Glass.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 42.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            content = content
        )
    }
}

/**
 * Real-audio-reactive liquid voice waveform bars.
 * When idle (mic not active and not speaking), renders a calm subtle baseline
 * so it never fakes an active microphone listening animation.
 */
@Composable
fun VoiceWaveform(
    isActive: Boolean,
    audioLevel: Float,
    isSpeaking: Boolean = false,
    barCount: Int = 26,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val phase = rememberInfiniteTransition(label = "voice_wave_phase").animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase_val"
    ).value

    val smoothLevel = remember { Animatable(0f) }
    LaunchedEffect(isActive, audioLevel, isSpeaking) {
        val target = when {
            isActive -> audioLevel.coerceIn(0.05f, 1f)
            isSpeaking -> 0.55f
            else -> 0f
        }
        smoothLevel.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = if (target > smoothLevel.value) 75 else 180)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val step = w / barCount.coerceAtLeast(1)
        val barWidth = (step * 0.44f).coerceAtLeast(2.5.dp.toPx())
        val amp = smoothLevel.value

        val gradient = Brush.horizontalGradient(
            listOf(Color(0xFFA81724), primary, secondary, Color(0xFFFFB347), Color.White)
        )

        for (i in 0 until barCount) {
            val normalized = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val centerEnvelope = sin(normalized * Math.PI).toFloat().coerceAtLeast(0.18f)
            val dynamicWave = if (amp > 0.01f) {
                abs(sin(phase * 1.7f + i * 0.55f)) * 0.65f + 0.35f
            } else {
                0f
            }
            val barHeight = if (amp <= 0.01f) {
                3.dp.toPx()
            } else {
                (h * 0.12f + h * 0.80f * amp * centerEnvelope * dynamicWave).coerceAtLeast(4.dp.toPx())
            }
            val x = i * step + (step - barWidth) / 2f
            drawRoundRect(
                brush = gradient,
                topLeft = Offset(x, cy - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (amp <= 0.01f) 0.25f else 0.92f
            )
        }
    }
}
