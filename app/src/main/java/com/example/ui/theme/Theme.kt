package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.settings.AppThemeMode
import com.example.settings.AppUserSettings
import com.example.settings.isArgbDark

val LocalAppUserSettings = compositionLocalOf { AppUserSettings() }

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

private val AmoledColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = CrispWhite,
    primaryContainer = Color(0xFF0A336D),
    onPrimaryContainer = CrispWhite,
    secondary = SoftPurple,
    onSecondary = CrispWhite,
    secondaryContainer = Color(0xFF21184A),
    onSecondaryContainer = SoftPurpleLight,
    tertiary = ElectricBlueBright,
    onTertiary = Color.Black,
    background = Color.Black,
    onBackground = CrispWhite,
    surface = Color(0xFF050507),
    onSurface = CrispWhite,
    surfaceVariant = Color(0xFF0F0F14),
    onSurfaceVariant = Color(0xFFD5DCE6),
    surfaceContainerLow = Color(0xFF08080B),
    surfaceContainer = Color(0xFF0F0F14),
    surfaceContainerHigh = Color(0xFF171720),
    surfaceContainerHighest = Color(0xFF20202B),
    outline = Color(0xFF3E3E4E),
    outlineVariant = Color(0xFF242430),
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
    val LightPrimaryContainer = Color(0xFFD9EAFF)
    val LightSecondaryContainer = Color(0xFFEDE9FE)
    val LightSecondaryInk = Color(0xFF3B1F8E)
    val LightHigh = Color(0xFFDDE7F6)
    val LightHighest = Color(0xFFD0DEF2)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun buildCustomColorScheme(settings: AppUserSettings): ColorScheme {
    val primary = Color(settings.customPrimaryArgb.toInt())
    val secondary = Color(settings.customSecondaryArgb.toInt())
    val accent = Color(settings.customAccentArgb.toInt())
    val bg = Color(settings.customBackgroundArgb.toInt())
    val card = Color(settings.customCardArgb.toInt())
    val text = Color(settings.customTextArgb.toInt())
    val navBar = Color(settings.customNavBarArgb.toInt())

    val isDarkBg = isArgbDark(settings.customBackgroundArgb)
    val onPrimary = if (primary.luminance() < 0.5f) CrispWhite else LightNavyInk
    val onSecondary = if (secondary.luminance() < 0.5f) CrispWhite else LightNavyInk
    val onTertiary = if (accent.luminance() < 0.5f) CrispWhite else LightNavyInk
    val mutedText = lerp(text, bg, if (isDarkBg) 0.28f else 0.34f)
    val containerLow = lerp(bg, card, 0.45f)
    val containerHigh = lerp(card, if (isDarkBg) CrispWhite else LightNavyInk, if (isDarkBg) 0.08f else 0.06f)
    val containerHighest = lerp(card, if (isDarkBg) CrispWhite else LightNavyInk, if (isDarkBg) 0.15f else 0.12f)
    val outline = lerp(bg, text, if (isDarkBg) 0.26f else 0.30f)

    return if (isDarkBg) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = lerp(primary, bg, 0.62f),
            onPrimaryContainer = CrispWhite,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = lerp(secondary, bg, 0.62f),
            onSecondaryContainer = CrispWhite,
            tertiary = accent,
            onTertiary = onTertiary,
            background = bg,
            onBackground = text,
            surface = navBar,
            onSurface = text,
            surfaceVariant = card,
            onSurfaceVariant = mutedText,
            surfaceContainerLow = containerLow,
            surfaceContainer = card,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = outline,
            outlineVariant = containerHigh,
            error = LivePulseRed,
            onError = CrispWhite
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = lerp(primary, CrispWhite, 0.80f),
            onPrimaryContainer = text,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = lerp(secondary, CrispWhite, 0.82f),
            onSecondaryContainer = text,
            tertiary = accent,
            onTertiary = onTertiary,
            background = bg,
            onBackground = text,
            surface = navBar,
            onSurface = text,
            surfaceVariant = card,
            onSurfaceVariant = mutedText,
            surfaceContainerLow = containerLow,
            surfaceContainer = card,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = outline,
            outlineVariant = containerHigh,
            error = LivePulseRed,
            onError = CrispWhite
        )
    }
}

private fun applyHighContrast(scheme: ColorScheme, isDark: Boolean): ColorScheme {
    val highText = if (isDark) Color.White else Color.Black
    val highMuted = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val highOutline = if (isDark) Color(0xFFCBD5E1) else Color(0xFF1E293B)
    return scheme.copy(
        onBackground = highText,
        onSurface = highText,
        onSurfaceVariant = highMuted,
        outline = highOutline,
        outlineVariant = highOutline.copy(alpha = 0.7f)
    )
}

fun resolveColorScheme(
    systemDark: Boolean,
    darkTheme: Boolean,
    userSettings: AppUserSettings?,
    dynamicDark: ColorScheme? = null,
    dynamicLight: ColorScheme? = null
): Pair<ColorScheme, Boolean> {
    val settings = userSettings
    if (settings == null) {
        val base = if (darkTheme) DarkColorScheme else LightColorScheme
        return base to darkTheme
    }

    val (rawScheme, isDarkResolved) = when (settings.themeMode) {
        AppThemeMode.DARK -> DarkColorScheme to true
        AppThemeMode.LIGHT -> LightColorScheme to false
        AppThemeMode.AMOLED -> AmoledColorScheme to true
        AppThemeMode.SYSTEM -> (if (systemDark) DarkColorScheme else LightColorScheme) to systemDark
        AppThemeMode.DYNAMIC -> {
            val chosen = if (systemDark) (dynamicDark ?: DarkColorScheme) else (dynamicLight ?: LightColorScheme)
            chosen to systemDark
        }
        AppThemeMode.CUSTOM -> buildCustomColorScheme(settings) to isArgbDark(settings.customBackgroundArgb)
    }

    val finalScheme = if (settings.highContrastMode) {
        applyHighContrast(rawScheme, isDarkResolved)
    } else {
        rawScheme
    }
    return finalScheme to isDarkResolved
}

@Composable
fun IpTvChannelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    userSettings: AppUserSettings? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val dynamicDark = if (userSettings?.themeMode == AppThemeMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        null
    }
    val dynamicLight = if (userSettings?.themeMode == AppThemeMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(context)
    } else {
        null
    }

    val (colorScheme, isDarkResolved) = resolveColorScheme(
        systemDark = systemDark,
        darkTheme = darkTheme,
        userSettings = userSettings,
        dynamicDark = dynamicDark,
        dynamicLight = dynamicLight
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDarkResolved
                controller.isAppearanceLightNavigationBars = !isDarkResolved
            }
        }
    }

    val effectiveSettings = userSettings ?: AppUserSettings(
        themeMode = if (darkTheme) AppThemeMode.DARK else AppThemeMode.LIGHT
    )
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * effectiveSettings.fontScaleOption.scale).coerceIn(0.8f, 1.55f)
    )

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalAppUserSettings provides effectiveSettings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}

