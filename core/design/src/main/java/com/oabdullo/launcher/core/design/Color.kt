package com.oabdullo.launcher.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Theme-dependent "chrome" colors (background, surfaces, rail, HVAC strip).
 * The card brand colors (drive mode brown, weather blue, media green, ...)
 * stay the same in both themes, as in Toyota's light/dark modes.
 */
@Immutable
data class ToyotaPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outlineSubtle: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val appRailBackground: Color,
    val appRailIconInactive: Color,
    val hvacBg: Color,
    val hvacOn: Color,
)

/** The original near-black dashboard, reverse-engineered from the reference screenshot. */
val ToyotaDarkPalette = ToyotaPalette(
    isDark = true,
    background = Color(0xFF0E0E10),
    surface = Color(0xFF1A1A1D),
    surfaceVariant = Color(0xFF26262B),
    outlineSubtle = Color(0xFF2F2F35),
    onSurface = Color(0xFFF2F2F2),
    onSurfaceMuted = Color(0xFFB7B7BC),
    appRailBackground = Color(0xFFEDE9E2),
    appRailIconInactive = Color(0xFF1A1A1D),
    hvacBg = Color(0xFF000000),
    hvacOn = Color(0xFFFFFFFF),
)

/** Light mode: warm off-white chrome with dark text; cards keep their brand colors. */
val ToyotaLightPalette = ToyotaPalette(
    isDark = false,
    background = Color(0xFFF3F1EC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE4E1DA),
    outlineSubtle = Color(0xFFD6D2CA),
    onSurface = Color(0xFF1A1A1D),
    onSurfaceMuted = Color(0xFF5C5C63),
    appRailBackground = Color(0xFFFFFFFF),
    appRailIconInactive = Color(0xFF1A1A1D),
    hvacBg = Color(0xFFFFFFFF),
    hvacOn = Color(0xFF1A1A1D),
)

val LocalToyotaPalette = staticCompositionLocalOf { ToyotaDarkPalette }

/**
 * Toyota Multimedia palette.
 *
 * Chrome colors are read from [LocalToyotaPalette] so the whole launcher
 * follows light/dark mode (set by [HeadUnitLauncherTheme]); brand colors are
 * constants. Chrome getters are @Composable, so use them inside composition.
 */
object ToyotaColors {
    // Chrome (theme-dependent)
    val Background: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.background
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.surface
    val SurfaceVariant: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.surfaceVariant
    val OutlineSubtle: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.outlineSubtle
    val OnSurface: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.onSurface
    val OnSurfaceMuted: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.onSurfaceMuted

    // App rail
    val AppRailBackground: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.appRailBackground
    val AppRailIconActive = Color(0xFFFFFFFF)
    val AppRailIconActiveBg = Color(0xFF1F5BFF)
    val AppRailIconInactive: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.appRailIconInactive

    // Drive mode card (warm brown / mocha)
    val DriveModeBg = Color(0xFF6E5447)
    val DriveModeChip = Color(0xFF5C4538)
    val DriveModeOnBg = Color(0xFFFFFFFF)

    // Weather card (deep sky blue)
    val WeatherBg = Color(0xFF2A6AD8)
    val WeatherSun = Color(0xFFFFC32E)
    val WeatherOnBg = Color(0xFFFFFFFF)

    // Media card (green)
    val MediaBg = Color(0xFF2E8F4F)
    val MediaOnBg = Color(0xFFFFFFFF)
    val MediaArtBg = Color(0xFFFFFFFF)

    // Navigation card (slate)
    val NavBg = Color(0xFF34475E)
    val NavOnBg = Color(0xFFFFFFFF)

    // EV card (teal)
    val EvBg = Color(0xFF0F7A6C)
    val EvOnBg = Color(0xFFFFFFFF)
    val EvAccent = Color(0xFF7CF2C8)

    // HVAC strip
    val HvacBg: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.hvacBg
    val HvacOn: Color @Composable @ReadOnlyComposable get() = LocalToyotaPalette.current.hvacOn
    val HvacAccentRed = Color(0xFFE0533D)
    val HvacAccentBlue = Color(0xFF3D8BE0)
    val HvacSyncOn = Color(0xFF1F5BFF)
}
