package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SmartAlarmDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberOnPrimary,
    primaryContainer = AmberPrimaryContainer,
    onPrimaryContainer = AmberPrimary,
    secondary = AmberSecondary,
    onSecondary = AmberOnPrimary,
    secondaryContainer = AmberSecondaryContainer,
    onSecondaryContainer = AmberSecondary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
    error = ErrorRed,
    errorContainer = ErrorContainer,
    onError = ObsidianBg,
    onErrorContainer = ErrorRed
)

private val SmartAlarmShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SmartAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SmartAlarmDarkColorScheme,
        typography = SmartAlarmTypography,
        shapes = SmartAlarmShapes,
        content = content
    )
}
