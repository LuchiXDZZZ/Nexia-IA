package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NexiaDarkColorScheme = darkColorScheme(
    primary = NexiaCyan,
    onPrimary = NexiaCyanOnDark,
    primaryContainer = NexiaCyanContainerDark,
    onPrimaryContainer = Color(0xFFCCF5FC),
    secondary = NexiaIndigo,
    onSecondary = Color(0xFF0F1338),
    secondaryContainer = NexiaIndigoContainerDark,
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = NexiaAmber,
    onTertiary = Color(0xFF2B1C00),
    tertiaryContainer = NexiaAmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = Color(0xFF070B14),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2B3B5E),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1E2B45),
    error = NexiaCoral,
    onError = Color(0xFF3E0515),
    errorContainer = Color(0xFF4C1121),
    onErrorContainer = Color(0xFFFFD9DF),
)

private val NexiaLightColorScheme = lightColorScheme(
    primary = NexiaCyanDeep,
    onPrimary = Color.White,
    primaryContainer = NexiaCyanContainerLight,
    onPrimaryContainer = Color(0xFF063B47),
    secondary = NexiaIndigoDeep,
    onSecondary = Color.White,
    secondaryContainer = NexiaIndigoContainerLight,
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = NexiaAmberDeep,
    onTertiary = Color.White,
    tertiaryContainer = NexiaAmberContainerLight,
    onTertiaryContainer = Color(0xFF451A03),
    background = PearlBg,
    onBackground = PearlTextPrimary,
    surface = PearlSurface,
    onSurface = PearlTextPrimary,
    surfaceVariant = PearlSurfaceHigh,
    onSurfaceVariant = PearlTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = PearlSurfaceHigh,
    surfaceContainerHigh = PearlSurfaceHighest,
    surfaceContainerHighest = Color(0xFFCFDCEB),
    outline = PearlBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = NexiaCoralDeep,
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF4C0519),
)

val NexiaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NexiaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) NexiaDarkColorScheme else NexiaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NexiaTypography,
        shapes = NexiaShapes,
        content = content,
    )
}
