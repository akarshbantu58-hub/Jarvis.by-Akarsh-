package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.settings.AccentPreset
import com.example.settings.ThemeMode

val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

fun resolveAccentColor(preset: AccentPreset, customArgb: Long): Color {
    return when (preset) {
        AccentPreset.CUSTOM -> Color(customArgb)
        else -> Color(preset.primaryHex)
    }
}

@Composable
fun JarvisTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.CYAN,
    customAccentArgb: Long = 0xFF00E5FF,
    content: @Composable () -> Unit
) {
    val accent = resolveAccentColor(accentPreset, customAccentArgb)
    val colorScheme = if (themeMode == ThemeMode.DARK) {
        darkColorScheme(
            primary = accent,
            onPrimary = DeepObsidian,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = accent,
            secondary = CobaltGlow,
            onSecondary = TextPrimaryDark,
            secondaryContainer = MidnightElevated,
            onSecondaryContainer = TextPrimaryDark,
            tertiary = EmeraldMatrix,
            background = DeepObsidian,
            onBackground = TextPrimaryDark,
            surface = MidnightSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = MidnightCard,
            onSurfaceVariant = TextSecondaryDark,
            outline = accent.copy(alpha = 0.35f),
            error = CrimsonReactor,
            onError = Color.White
        )
    } else {
        val darkenedAccent = Color(
            red = (accent.red * 0.72f).coerceIn(0f, 1f),
            green = (accent.green * 0.72f).coerceIn(0f, 1f),
            blue = (accent.blue * 0.72f).coerceIn(0f, 1f),
            alpha = 1f
        )
        lightColorScheme(
            primary = darkenedAccent,
            onPrimary = Color.White,
            primaryContainer = darkenedAccent.copy(alpha = 0.14f),
            onPrimaryContainer = darkenedAccent,
            secondary = CobaltGlow,
            onSecondary = Color.White,
            secondaryContainer = LightHoloCard,
            onSecondaryContainer = TextPrimaryLight,
            tertiary = EmeraldMatrix,
            background = LightHoloBg,
            onBackground = TextPrimaryLight,
            surface = LightHoloSurface,
            onSurface = TextPrimaryLight,
            surfaceVariant = LightHoloCard,
            onSurfaceVariant = TextSecondaryLight,
            outline = darkenedAccent.copy(alpha = 0.4f),
            error = CrimsonReactor,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
