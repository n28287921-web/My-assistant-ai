package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class JarvisHudPalette(
    val success: Color = JarvisSuccess,
    val warning: Color = JarvisWarning,
    val danger: Color = JarvisDanger,
    val hudBorder: Color = HudOutline,
    val glowCyan: Color = ArcCyan,
    val isDark: Boolean = true
)

val LocalJarvisHudPalette = staticCompositionLocalOf { JarvisHudPalette() }

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = OnArcCyan,
    primaryContainer = ArcCyanContainer,
    onPrimaryContainer = Color(0xFFB3F6FF),
    secondary = ElectricCobalt,
    onSecondary = Color.White,
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = Color(0xFFD6E4FF),
    tertiary = TealPulse,
    onTertiary = Color(0xFF00201C),
    background = ObsidianBg,
    onBackground = HudTextPrimary,
    surface = ObsidianSurface,
    onSurface = HudTextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = HudTextSecondary,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = HudOutline,
    error = JarvisDanger,
    onError = Color.White
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = DaylightPrimary,
    onPrimary = Color.White,
    primaryContainer = DaylightPrimaryContainer,
    onPrimaryContainer = Color(0xFF00202C),
    secondary = DaylightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = DaylightTextPrimary,
    surface = DaylightSurface,
    onSurface = DaylightTextPrimary,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightTextSecondary,
    surfaceContainerHigh = Color(0xFFECF2FA),
    outline = DaylightOutline,
    error = JarvisDanger,
    onError = Color.White
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) JarvisDarkColorScheme else JarvisLightColorScheme
    val hudPalette = if (darkTheme) {
        JarvisHudPalette(
            success = JarvisSuccess,
            warning = JarvisWarning,
            danger = JarvisDanger,
            hudBorder = HudOutline,
            glowCyan = ArcCyan,
            isDark = true
        )
    } else {
        JarvisHudPalette(
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626),
            hudBorder = DaylightOutline,
            glowCyan = DaylightPrimary,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalJarvisHudPalette provides hudPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
