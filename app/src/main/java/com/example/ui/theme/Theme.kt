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
    accentPreset: AccentPreset = AccentPreset.RED,
    customAccentArgb: Long = 0xFFFF3B30,
    content: @Composable () -> Unit
) {
    val accent = resolveAccentColor(accentPreset, customAccentArgb)
    val colorScheme = if (themeMode == ThemeMode.DARK) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = JarvisAmber,
            secondary = JarvisPrimaryOrange,
            onSecondary = DeepObsidian,
            secondaryContainer = MidnightElevated,
            onSecondaryContainer = TextPrimaryDark,
            tertiary = JarvisAmber,
            onTertiary = DeepObsidian,
            background = DeepObsidian,
            onBackground = TextPrimaryDark,
            surface = MidnightSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = MidnightCard,
            onSurfaceVariant = TextSecondaryDark,
            outline = accent.copy(alpha = 0.34f),
            error = JarvisPrimaryRed,
            onError = Color.White
        )
    } else {
        val accessiblePrimary = Color(
            red = (accent.red * 0.80f).coerceIn(0f, 1f),
            green = (accent.green * 0.65f).coerceIn(0f, 1f),
            blue = (accent.blue * 0.65f).coerceIn(0f, 1f),
            alpha = 1f
        )
        lightColorScheme(
            primary = accessiblePrimary,
            onPrimary = Color.White,
            primaryContainer = accessiblePrimary.copy(alpha = 0.12f),
            onPrimaryContainer = JarvisDeepRed,
            secondary = Color(0xFFD96A00),
            onSecondary = Color.White,
            secondaryContainer = LightHoloCard,
            onSecondaryContainer = TextPrimaryLight,
            tertiary = Color(0xFF289C47),
            background = LightHoloBg,
            onBackground = TextPrimaryLight,
            surface = LightHoloSurface,
            onSurface = TextPrimaryLight,
            surfaceVariant = LightHoloCard,
            onSurfaceVariant = TextSecondaryLight,
            outline = accessiblePrimary.copy(alpha = 0.32f),
            error = JarvisDeepRed,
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
