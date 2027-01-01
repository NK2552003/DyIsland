package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val IslandMonochromeDarkColorScheme = darkColorScheme(
    primary = MonoWhite,
    onPrimary = MonoVoid,
    primaryContainer = Color(0xFF27272B),
    onPrimaryContainer = MonoWhite,
    secondary = MonoSilver,
    onSecondary = MonoVoid,
    secondaryContainer = Color(0xFF1F1F23),
    onSecondaryContainer = MonoOffWhite,
    tertiary = Color(0xFFD4D4D8),
    onTertiary = MonoVoid,
    tertiaryContainer = Color(0xFF242428),
    onTertiaryContainer = MonoWhite,
    error = CoralCall,
    onError = Color(0xFF3E0012),
    errorContainer = CoralCallContainer,
    onErrorContainer = Color(0xFFFFD9DF),
    background = MonoVoid,
    onBackground = TextPrimaryDark,
    surface = MonoSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = MonoCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = MonoVoid,
    surfaceContainerLow = MonoSurface,
    surfaceContainer = MonoCard,
    surfaceContainerHigh = MonoCardHigh,
    surfaceContainerHighest = Color(0xFF2A2A2F),
    outline = Color(0xFF3A3A40),
    outlineVariant = MonoHairline
)

private val IslandMonochromeLightColorScheme = lightColorScheme(
    primary = Color(0xFF111113),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF52525B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF4F4F5),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFF27272A),
    onTertiary = Color.White,
    error = Color(0xFFE11D48),
    onError = Color.White,
    background = MistBackground,
    onBackground = TextPrimaryLight,
    surface = MistSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = MistCard,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainer = MistSurface,
    surfaceContainerHigh = MistCard,
    outline = Color(0xFFD4D4D8),
    outlineVariant = Color(0xFFE4E4E7)
)

val IslandShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun IslandTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val base = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            // Keep deep OLED black backdrop in dark mode even when dynamic wallpaper accents are active
            if (darkTheme) {
                base.copy(
                    background = MonoVoid,
                    surface = MonoSurface,
                    surfaceContainerLowest = MonoVoid,
                    surfaceContainerLow = MonoSurface,
                    surfaceContainer = MonoCard,
                    surfaceContainerHigh = MonoCardHigh
                )
            } else {
                base
            }
        }
        darkTheme -> IslandMonochromeDarkColorScheme
        else -> IslandMonochromeLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = IslandTypography,
        shapes = IslandShapes,
        content = content
    )
}
