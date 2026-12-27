package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = CrispWhite,
    primaryContainer = ElectricBlueGlow,
    onPrimaryContainer = CrispWhite,
    secondary = SoftPurple,
    onSecondary = CrispWhite,
    secondaryContainer = SoftPurpleContainer,
    onSecondaryContainer = SoftPurpleLight,
    tertiary = ElectricBlueBright,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = CrispWhite,
    surface = DeepNavy,
    onSurface = CrispWhite,
    surfaceVariant = NavySurface,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceElevated,
    surfaceContainerHighest = NavySurfaceHighest,
    outline = NavyOutline,
    outlineVariant = NavySurfaceElevated,
    error = LivePulseRed,
    onError = CrispWhite
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = CrispWhite,
    primaryContainer = ColorTokens.LightPrimaryContainer,
    onPrimaryContainer = LightNavyInk,
    secondary = SoftPurple,
    onSecondary = CrispWhite,
    secondaryContainer = ColorTokens.LightSecondaryContainer,
    onSecondaryContainer = ColorTokens.LightSecondaryInk,
    tertiary = ElectricBlueGlow,
    onTertiary = CrispWhite,
    background = LightCanvas,
    onBackground = LightNavyInk,
    surface = LightSurface,
    onSurface = LightNavyInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMutedInk,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = ColorTokens.LightHigh,
    surfaceContainerHighest = ColorTokens.LightHighest,
    outline = LightOutline,
    outlineVariant = LightSurfaceVariant,
    error = LivePulseRed,
    onError = CrispWhite
)

private object ColorTokens {
    val LightPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFD9EAFF)
    val LightSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFEDE9FE)
    val LightSecondaryInk = androidx.compose.ui.graphics.Color(0xFF3B1F8E)
    val LightHigh = androidx.compose.ui.graphics.Color(0xFFDDE7F6)
    val LightHighest = androidx.compose.ui.graphics.Color(0xFFD0DEF2)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IpTvChannelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
