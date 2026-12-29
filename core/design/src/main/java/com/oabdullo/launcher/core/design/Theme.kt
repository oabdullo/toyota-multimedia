package com.oabdullo.launcher.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val AccentBlue = androidx.compose.ui.graphics.Color(0xFF1F5BFF)

private fun colorSchemeFor(p: ToyotaPalette) = if (p.isDark) {
    darkColorScheme(
        background = p.background,
        surface = p.surface,
        surfaceVariant = p.surfaceVariant,
        onBackground = p.onSurface,
        onSurface = p.onSurface,
        onSurfaceVariant = p.onSurfaceMuted,
        primary = AccentBlue,
        onPrimary = androidx.compose.ui.graphics.Color.White,
        secondary = ToyotaColors.WeatherBg,
        outline = p.outlineSubtle,
    )
} else {
    lightColorScheme(
        background = p.background,
        surface = p.surface,
        surfaceVariant = p.surfaceVariant,
        onBackground = p.onSurface,
        onSurface = p.onSurface,
        onSurfaceVariant = p.onSurfaceMuted,
        primary = AccentBlue,
        onPrimary = androidx.compose.ui.graphics.Color.White,
        secondary = ToyotaColors.WeatherBg,
        outline = p.outlineSubtle,
    )
}

/**
 * Launcher theme. [darkTheme] switches the chrome palette (see [ToyotaPalette]);
 * the default is the original dark dashboard.
 */
@Composable
fun HeadUnitLauncherTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) ToyotaDarkPalette else ToyotaLightPalette
    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalToyotaPalette provides palette,
    ) {
        MaterialTheme(
            colorScheme = colorSchemeFor(palette),
            typography = ToyotaTypography,
            content = content,
        )
    }
}
