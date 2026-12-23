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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.graphicsLayer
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
 * Full-screen animated shader gradient backdrop (`GradientBackground` + subtle dark scrim)
 * applied globally across JARVIS screens and the voice invocation activity.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    content: @Composable () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val isDark = remember(bg) {
        (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) < 0.5f
    }
    val palette = if (isDark) ShaderGradientPalette.PaperDark else ShaderGradientPalette.PaperLight

    Box(modifier = modifier.fillMaxSize()) {
        GradientBackground(
            palette = palette,
            intensity = intensity
        )
        content()
    }
}

enum class GlassButtonSize { SM, DEFAULT, LG, ICON }

/**
 * Core semi-transparent liquid glass card inspired by the conic-rim glass spec:
 * airy translucent angled fill (-75°), dual opposing conic specular border,
 * soft inner edge bevel, and subtle top sheen so the animated shader shines through.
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
    val bg = MaterialTheme.colorScheme.background
    val isDark = remember(bg) {
        (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) < 0.5f
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "glass_card_scale"
    )

    val cardBaseColor = if (isDark) {
        Color.White.copy(alpha = if (highlightBorder) 0.11f else 0.075f)
    } else {
        Color.White.copy(alpha = if (highlightBorder) 0.52f else 0.38f)
    }

    val conicBorderBrush = if (highlightBorder) {
        Brush.sweepGradient(
            0.00f to Color.White.copy(alpha = 0.62f),
            0.14f to accent.copy(alpha = 0.38f),
            0.35f to Color.White.copy(alpha = 0.06f),
            0.50f to Color.White.copy(alpha = 0.56f),
            0.66f to Color(0xFFFF8A24).copy(alpha = 0.34f),
            0.86f to Color.White.copy(alpha = 0.08f),
            1.00f to Color.White.copy(alpha = 0.62f)
        )
    } else {
        Brush.sweepGradient(
            0.00f to Color.White.copy(alpha = if (isDark) 0.42f else 0.68f),
            0.12f to Color.White.copy(alpha = 0.06f),
            0.38f to Color.White.copy(alpha = 0.05f),
            0.50f to Color.White.copy(alpha = if (isDark) 0.38f else 0.60f),
            0.65f to Color.White.copy(alpha = 0.05f),
            0.88f to Color.White.copy(alpha = 0.06f),
            1.00f to Color.White.copy(alpha = if (isDark) 0.42f else 0.68f)
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(cornerRadius))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = cardBaseColor,
        border = BorderStroke(1.dp, conicBorderBrush),
        tonalElevation = 0.dp,
        shadowElevation = if (highlightBorder) 10.dp else 5.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.06f),
                                Color.White.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.04f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        },
                        start = Offset(0f, 0f),
                        end = Offset(900f, 260f)
                    )
                )
                .padding(contentPadding)
        ) {
            Column(content = content)
        }
    }
}

/**
 * Semi-transparent Liquid Glass pill button faithfully implementing the conic-rim
 * glass-button aesthetic: angled translucent fill (-75°), dual opposing conic specular
 * border (--angle-1), diagonal screen sheen sweep (--angle-2), 3D press tilt & scale.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    size: GlassButtonSize = GlassButtonSize.DEFAULT,
    testTag: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val isDark = remember(bg) {
        (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) < 0.5f
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "glass_btn_scale"
    )
    val tiltX by animateFloatAsState(
        targetValue = if (pressed && enabled) 12f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 460f),
        label = "glass_btn_tilt"
    )
    val sheenShift by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.45f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "glass_btn_sheen"
    )

    val minHeight = when (size) {
        GlassButtonSize.SM -> 48.dp
        GlassButtonSize.DEFAULT -> 48.dp
        GlassButtonSize.LG -> 56.dp
        GlassButtonSize.ICON -> 48.dp
    }
    val hPadding = when (size) {
        GlassButtonSize.SM -> 16.dp
        GlassButtonSize.DEFAULT -> 22.dp
        GlassButtonSize.LG -> 30.dp
        GlassButtonSize.ICON -> 12.dp
    }

    val bgBrush = when {
        !enabled -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.04f),
                Color.White.copy(alpha = 0.06f)
            )
        )
        primary -> Brush.linearGradient(
            listOf(
                Color(0xFFA81724).copy(alpha = if (isDark) 0.42f else 0.72f),
                accent.copy(alpha = if (isDark) 0.50f else 0.78f),
                Color(0xFFFF8A24).copy(alpha = if (isDark) 0.38f else 0.68f)
            )
        )
        isDark -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.055f),
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.055f)
            )
        )
        else -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.54f),
                Color.White.copy(alpha = 0.28f)
            )
        )
    }

    val conicBorderBrush = Brush.sweepGradient(
        0.00f to Color.White.copy(alpha = if (pressed) 0.72f else 0.52f),
        0.10f to Color.Transparent,
        0.40f to Color.Transparent,
        0.50f to Color.White.copy(alpha = if (pressed) 0.68f else 0.48f),
        0.60f to Color.Transparent,
        0.92f to Color.Transparent,
        1.00f to Color.White.copy(alpha = if (pressed) 0.72f else 0.52f)
    )

    Surface(
        modifier = modifier
            .height(minHeight)
            .then(if (size == GlassButtonSize.ICON) Modifier.width(minHeight) else Modifier)
            .graphicsLayer {
                cameraDistance = 12f * density
                scaleX = scale
                scaleY = scale
                rotationX = tiltX
            }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, conicBorderBrush),
        shadowElevation = if (pressed) 2.dp else if (primary && enabled) 10.dp else 5.dp
    ) {
        Box(
            modifier = Modifier.background(bgBrush)
        ) {
            // Diagonal screen sheen highlight (--angle-2 sweep)
            Canvas(modifier = Modifier.matchParentSize()) {
                val offset = sheenShift * this.size.width * 0.6f
                drawRect(
                    brush = Brush.linearGradient(
                        0.0f to Color.Transparent,
                        0.40f to Color.White.copy(alpha = 0.02f),
                        0.50f to Color.White.copy(alpha = if (pressed) 0.34f else 0.18f),
                        0.60f to Color.Transparent,
                        1.0f to Color.Transparent,
                        start = Offset(-this.size.width * 0.25f + offset, 0f),
                        end = Offset(this.size.width * 0.95f + offset, this.size.height)
                    )
                )
            }
            Row(
                modifier = Modifier
                    .height(minHeight)
                    .padding(horizontal = hPadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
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
 * Floating translucent capsule navigation bar styled with a wider beveled
 * refractive glass rim, subtle chromatic edge dispersion, and frosted active lens bubble.
 */
@Composable
fun GlassNavigationBar(
    items: List<GlassNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(42.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            // Optional OS blur behind the refractive lens bar (Android 12+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .blur(22.dp)
                        .background(Color.White.copy(alpha = 0.05f))
                )
            }

            // Wide beveled refractive glass rim & specular top/bottom lens curves
            Canvas(modifier = Modifier.matchParentSize()) {
                val r = size.height / 2f
                // Soft internal chromatic amber/cyan caustic sheen
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF67D8FF).copy(alpha = 0.10f),
                            Color(0xFFFFB347).copy(alpha = 0.11f),
                            Color(0xFFFF8A24).copy(alpha = 0.09f),
                            Color(0xFF67D8FF).copy(alpha = 0.10f)
                        )
                    ),
                    cornerRadius = CornerRadius(r, r)
                )
                // Wide refractive outer bevel band
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.White.copy(alpha = 0.07f),
                            Color.White.copy(alpha = 0.05f),
                            Color.White.copy(alpha = 0.28f)
                        )
                    ),
                    topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                    size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
                    cornerRadius = CornerRadius(r - 2.dp.toPx(), r - 2.dp.toPx()),
                    style = Stroke(width = 4.dp.toPx())
                )
                // Crisp specular outer hairline edge
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.58f),
                            Color(0xFF7DD3FC).copy(alpha = 0.28f),
                            Color(0xFFFFB347).copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.48f)
                        )
                    ),
                    topLeft = Offset(0.75.dp.toPx(), 0.75.dp.toPx()),
                    size = Size(size.width - 1.5.dp.toPx(), size.height - 1.5.dp.toPx()),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.id == selectedId
                    val tint by animateColorAsState(
                        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                        animationSpec = tween(220),
                        label = "nav_tint_${item.id}"
                    )
                    val bubbleAlpha by animateFloatAsState(
                        targetValue = if (selected) 0.22f else 0f,
                        animationSpec = tween(240),
                        label = "nav_bubble_${item.id}"
                    )
                    val rimAlpha by animateFloatAsState(
                        targetValue = if (selected) 0.42f else 0f,
                        animationSpec = tween(240),
                        label = "nav_rim_${item.id}"
                    )
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(30.dp))
                            .clickable { onSelect(item.id) }
                            .semantics { contentDescription = item.label },
                        shape = RoundedCornerShape(30.dp),
                        color = Color.White.copy(alpha = bubbleAlpha),
                        border = if (selected) {
                            BorderStroke(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = rimAlpha),
                                        Color.White.copy(alpha = rimAlpha * 0.28f),
                                        Color.White.copy(alpha = rimAlpha * 0.65f)
                                    )
                                )
                            )
                        } else null
                    ) {
                        Column(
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
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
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
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(
            1.dp,
            Brush.sweepGradient(
                0.00f to Color.White.copy(alpha = 0.45f),
                0.15f to accent.copy(alpha = 0.20f),
                0.42f to Color.White.copy(alpha = 0.05f),
                0.50f to Color.White.copy(alpha = 0.40f),
                0.75f to accent.copy(alpha = 0.14f),
                1.00f to Color.White.copy(alpha = 0.45f)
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
