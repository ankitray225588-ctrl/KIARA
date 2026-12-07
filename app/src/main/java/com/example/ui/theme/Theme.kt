package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KiaraDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = NavyVoid,
    primaryContainer = ColorTokens.CyanContainer,
    onPrimaryContainer = NeonCyan,
    secondary = NeonPurple,
    onSecondary = StarlightWhite,
    secondaryContainer = ColorTokens.PurpleContainer,
    onSecondaryContainer = ColorTokens.PurpleText,
    tertiary = NeonPink,
    onTertiary = StarlightWhite,
    tertiaryContainer = ColorTokens.PinkContainer,
    onTertiaryContainer = ColorTokens.PinkText,
    background = NavyVoid,
    onBackground = StarlightWhite,
    surface = NavyDeep,
    onSurface = StarlightWhite,
    surfaceVariant = NavySurface,
    onSurfaceVariant = StarlightMuted,
    surfaceContainerLow = NavyDeep,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceElevated,
    surfaceContainerHighest = NavySurfaceBright,
    outline = NeonBorder,
    outlineVariant = NeonBorderSubtle,
    error = NeonError,
    onError = NavyVoid
)

private object ColorTokens {
    val CyanContainer = androidx.compose.ui.graphics.Color(0xFF0A2E3F)
    val PurpleContainer = androidx.compose.ui.graphics.Color(0xFF28184B)
    val PurpleText = androidx.compose.ui.graphics.Color(0xFFE9D5FF)
    val PinkContainer = androidx.compose.ui.graphics.Color(0xFF3F1336)
    val PinkText = androidx.compose.ui.graphics.Color(0xFFFBCFE8)
}

val KiaraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun KiaraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = KiaraDarkColorScheme,
        typography = KiaraTypography,
        shapes = KiaraShapes,
        content = content
    )
}
