package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LiquidGlassDarkColorScheme = darkColorScheme(
    primary = IgCyan,
    onPrimary = ObsidianBlack,
    primaryContainer = SurfaceContainer,
    onPrimaryContainer = PureWhite,
    secondary = IgMagenta,
    onSecondary = PureWhite,
    tertiary = IgAmber,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = DeepCanvas,
    onSurface = PureWhite,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = MutedSlate,
    outline = SubtleDivider,
    error = BadgeRed,
    onError = PureWhite
)

@Composable
fun LiquidGlassTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiquidGlassDarkColorScheme,
        typography = Typography,
        content = content
    )
}
