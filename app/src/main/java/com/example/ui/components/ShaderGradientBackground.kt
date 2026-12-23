package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.example.settings.AnimationIntensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated AGSL fragment shader reproducing the silky organic swirling
 * mesh-gradient look of paper-design-shader-background in 100% native Android.
 * Features domain-warped trigonometric waves, rich chromatic blending, and subtle
 * anti-banding film grain.
 */
private const val PAPER_MESH_SHADER_SRC = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpeed;
uniform float4 uColor0;
uniform float4 uColor1;
uniform float4 uColor2;
uniform float4 uColor3;
uniform float4 uColor4;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float aspect = uResolution.x / max(uResolution.y, 1.0);
    float2 p = (uv - 0.5) * float2(aspect, 1.0);

    float t = uTime * uSpeed;

    // Gentle layered domain warp for silky liquid paper-shader swirls
    float2 q = p;
    q.x += 0.24 * sin(p.y * 2.3 + t * 0.65) + 0.12 * cos(p.x * 1.9 - t * 0.42);
    q.y += 0.22 * cos(p.x * 2.1 - t * 0.58) + 0.11 * sin(p.y * 2.4 + t * 0.37);

    float2 r = q;
    r.x += 0.16 * sin(q.y * 3.1 - t * 0.50);
    r.y += 0.16 * cos(q.x * 2.8 + t * 0.48);

    // 5 orbiting luminous mesh anchors
    float2 c1 = float2(-0.34 + 0.24 * sin(t * 0.43), -0.32 + 0.20 * cos(t * 0.37));
    float2 c2 = float2( 0.36 + 0.22 * cos(t * 0.39), -0.22 + 0.24 * sin(t * 0.51));
    float2 c3 = float2(-0.22 + 0.28 * cos(t * 0.47),  0.30 + 0.18 * sin(t * 0.33));
    float2 c4 = float2( 0.32 + 0.20 * sin(t * 0.41),  0.28 + 0.22 * cos(t * 0.45));

    float w1 = exp(-3.0 * dot(r - c1, r - c1));
    float w2 = exp(-2.7 * dot(r - c2, r - c2));
    float w3 = exp(-2.9 * dot(r - c3, r - c3));
    float w4 = exp(-2.6 * dot(r - c4, r - c4));

    float3 col = uColor0.rgb;
    col = mix(col, uColor1.rgb, clamp(w1 * 1.15, 0.0, 1.0));
    col = mix(col, uColor2.rgb, clamp(w2 * 1.12, 0.0, 1.0));
    col = mix(col, uColor3.rgb, clamp(w3 * 1.10, 0.0, 1.0));
    col = mix(col, uColor4.rgb, clamp(w4 * 1.08, 0.0, 1.0));

    // Soft swirling silk ribbon sheen
    float ribbon = 0.5 + 0.5 * sin(r.x * 2.7 + r.y * 2.1 + t * 0.72);
    col += (ribbon - 0.5) * 0.06;

    // Gentle vignette to frame UI glass cards cleanly
    float vig = 1.0 - smoothstep(0.45, 1.35, length(p));
    col *= (0.80 + 0.20 * vig);

    // Subtle film-grain dither prevents gradient banding
    float grain = (hash21(fragCoord + fract(t) * 100.0) - 0.5) * 0.018;
    col = clamp(col + grain, 0.0, 1.0);

    return half4(half3(col), 1.0);
}
"""

/**
 * Palette presets for the native [GradientBackground] shader.
 */
data class ShaderGradientPalette(
    val base: Color,
    val orb1: Color,
    val orb2: Color,
    val orb3: Color,
    val orb4: Color,
    val scrimColor: Color
) {
    companion object {
        val PaperDark = ShaderGradientPalette(
            base = Color(0xFF0A0D16),
            orb1 = Color(0xFF2349A8), // Deep electric sapphire
            orb2 = Color(0xFF6B2FF5), // Vivid violet indigo
            orb3 = Color(0xFFCC3B80), // Luminous magenta-rose
            orb4 = Color(0xFFFF7A3D), // Warm amber-coral glow
            scrimColor = Color.Black.copy(alpha = 0.20f) // Matches bg-black/20
        )

        val PaperLight = ShaderGradientPalette(
            base = Color(0xFFEFF2FA),
            orb1 = Color(0xFFA8C7FF),
            orb2 = Color(0xFFCBB6FF),
            orb3 = Color(0xFFFFBDD9),
            orb4 = Color(0xFFFFD3AE),
            scrimColor = Color.White.copy(alpha = 0.28f)
        )
    }
}

/**
 * Native Jetpack Compose equivalent of `paper-design-shader-background`'s `<GradientBackground />`
 * paired with the subtle `bg-black/20` dark scrim for crisp foreground legibility.
 *
 * Uses a real AGSL [RuntimeShader] on Android 13+ (API 33+) and a silky multi-layer animated
 * radial mesh [Canvas] fallback on Android 8–12 (API 26–32).
 */
@Composable
fun GradientBackground(
    modifier: Modifier = Modifier,
    palette: ShaderGradientPalette = ShaderGradientPalette.PaperDark,
    intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    speed: Float = 0.55f
) {
    val effective = rememberEffectiveAnimationIntensity(intensity)
    val cycleDurationMs = when (effective) {
        AnimationIntensity.HIGH -> 18_000
        AnimationIntensity.BALANCED -> 24_000
        AnimationIntensity.LOW -> 24_000
    }

    val timeSeconds: Float = if (effective == AnimationIntensity.LOW) {
        1.8f
    } else {
        val transition = rememberInfiniteTransition(label = "paper_shader_bg")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI * 10.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleDurationMs * 10, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "paper_shader_time"
        )
        phase
    }

    Box(modifier = modifier.fillMaxSize().background(palette.base)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AgslPaperShaderLayer(
                palette = palette,
                timeSeconds = timeSeconds,
                speed = speed
            )
        } else {
            MeshCanvasFallbackLayer(
                palette = palette,
                timeSeconds = timeSeconds,
                speed = speed
            )
        }

        // Exact bg-black/20 scrim overlay from the requested design for crisp card/text legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrimColor)
        )

        // Subtle 30dp dotted grid texture matching DottedBackground SVG pattern
        val isDark = remember(palette.base) {
            (0.299f * palette.base.red + 0.587f * palette.base.green + 0.114f * palette.base.blue) < 0.5f
        }
        DottedGridOverlay(
            dotColor = if (isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.11f)
        )
    }
}

/**
 * Native Compose port of the 30px SVG dot-grid pattern overlay.
 */
@Composable
fun DottedGridOverlay(
    dotColor: Color = Color.White.copy(alpha = 0.13f),
    spacingDp: Float = 30f,
    radiusDp: Float = 1f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val spacingPx = spacingDp * density
        val radiusPx = (radiusDp * density).coerceAtLeast(1f)
        val startOffset = 2f * density
        var y = startOffset
        while (y < size.height) {
            var x = startOffset
            while (x < size.width) {
                drawCircle(
                    color = dotColor,
                    radius = radiusPx,
                    center = Offset(x, y)
                )
                x += spacingPx
            }
            y += spacingPx
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslPaperShaderLayer(
    palette: ShaderGradientPalette,
    timeSeconds: Float,
    speed: Float
) {
    val shader = remember { RuntimeShader(PAPER_MESH_SHADER_SRC) }
    val brush = remember(shader) { ShaderBrush(shader) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uSpeed", speed)
        shader.setFloatUniform("uColor0", palette.base.red, palette.base.green, palette.base.blue, 1f)
        shader.setFloatUniform("uColor1", palette.orb1.red, palette.orb1.green, palette.orb1.blue, 1f)
        shader.setFloatUniform("uColor2", palette.orb2.red, palette.orb2.green, palette.orb2.blue, 1f)
        shader.setFloatUniform("uColor3", palette.orb3.red, palette.orb3.green, palette.orb3.blue, 1f)
        shader.setFloatUniform("uColor4", palette.orb4.red, palette.orb4.green, palette.orb4.blue, 1f)
        drawRect(brush = brush)
    }
}

@Composable
private fun MeshCanvasFallbackLayer(
    palette: ShaderGradientPalette,
    timeSeconds: Float,
    speed: Float
) {
    val t = timeSeconds * speed
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val maxSide = maxOf(w, h)

        drawRect(color = palette.base)

        val blobs = listOf(
            Triple(
                Offset(w * (0.20f + 0.16f * sin(t * 0.43f)), h * (0.18f + 0.12f * cos(t * 0.37f))),
                maxSide * 0.72f,
                palette.orb1.copy(alpha = 0.78f)
            ),
            Triple(
                Offset(w * (0.82f + 0.14f * cos(t * 0.39f)), h * (0.24f + 0.14f * sin(t * 0.51f))),
                maxSide * 0.68f,
                palette.orb2.copy(alpha = 0.76f)
            ),
            Triple(
                Offset(w * (0.26f + 0.18f * cos(t * 0.47f)), h * (0.78f + 0.12f * sin(t * 0.33f))),
                maxSide * 0.70f,
                palette.orb3.copy(alpha = 0.74f)
            ),
            Triple(
                Offset(w * (0.78f + 0.14f * sin(t * 0.41f)), h * (0.74f + 0.14f * cos(t * 0.45f))),
                maxSide * 0.68f,
                palette.orb4.copy(alpha = 0.72f)
            )
        )

        for ((center, radius, color) in blobs) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color, color.copy(alpha = color.alpha * 0.35f), Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }
    }
}
