package com.example.telegrambackupandroid.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val Navy = Color(0xFF0B1020)
internal val Cyan = Color(0xFF00F5FF)
internal val Magenta = Color(0xFFFF2BD6)
internal val Violet = Color(0xFF7C3CFF)
internal val Ice = Color(0xFFE9F1FF)

internal val LightColors = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = Navy,
    inversePrimary = Color(0xFFD0BCFF),
    secondary = Color(0xFF5500CB),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9DDFF),
    onSecondaryContainer = Navy,
    tertiary = Color(0xFF5500CB),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9DDFF),
    onTertiaryContainer = Navy,
    background = Ice,
    onBackground = Navy,
    surface = Ice,
    onSurface = Navy,
    surfaceVariant = Color(0xFFDCE6FA),
    onSurfaceVariant = Color(0xFF3A4666),
    surfaceTint = Violet,
    inverseSurface = Color(0xFF121A33),
    inverseOnSurface = Ice,
    surfaceDim = Color(0xFFDCE6FA),
    surfaceBright = Color(0xFFF3F7FF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F7FF),
    surfaceContainer = Ice,
    surfaceContainerHigh = Color(0xFFDCE6FA),
    surfaceContainerHighest = Color(0xFFDCE6FA),
    outline = Color(0xFF6A7A99),
    outlineVariant = Color(0xFFBCC9E0),
    error = Color(0xFFB91A24),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD7),
    onErrorContainer = Color(0xFF410004),
    scrim = Navy
)

internal val DarkColors = darkColorScheme(
    primary = Cyan,
    onPrimary = Navy,
    primaryContainer = Color(0xFF182242),
    onPrimaryContainer = Ice,
    inversePrimary = Violet,
    secondary = Color(0xFFD0BCFF),
    onSecondary = Color(0xFF23005C),
    secondaryContainer = Color(0xFF231D48),
    onSecondaryContainer = Color(0xFFD0BCFF),
    tertiary = Color(0xFFD0BCFF),
    onTertiary = Color(0xFF23005C),
    tertiaryContainer = Color(0xFF231D48),
    onTertiaryContainer = Color(0xFFD0BCFF),
    background = Navy,
    onBackground = Ice,
    surface = Color(0xFF121A33),
    onSurface = Ice,
    surfaceVariant = Color(0xFF182242),
    onSurfaceVariant = Color(0xFFB4C2E0),
    surfaceTint = Cyan,
    inverseSurface = Ice,
    inverseOnSurface = Navy,
    surfaceDim = Navy,
    surfaceBright = Color(0xFF182242),
    surfaceContainerLowest = Color(0xFF060913),
    surfaceContainerLow = Color(0xFF0F162C),
    surfaceContainer = Color(0xFF121A33),
    surfaceContainerHigh = Color(0xFF182242),
    surfaceContainerHighest = Color(0xFF182242),
    outline = Color(0xFF6F7FA6),
    outlineVariant = Color(0xFF28345C),
    error = Color(0xFFFFB3AD),
    onError = Color(0xFF68000A),
    errorContainer = Color(0xFF930013),
    onErrorContainer = Color(0xFFFFDAD7),
    scrim = Color.Black
)

@Immutable
internal data class NeonColors(
    val glass: Color,
    val glassBorder: Color,
    val solidOverlay: Color,
    val controlHighlight: Color,
    val controlShade: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color
)

internal val LightNeonColors = NeonColors(
    glass = Color.White.copy(alpha = .64f),
    glassBorder = Color.White.copy(alpha = .70f),
    solidOverlay = Color(0xFFF4F8FF),
    controlHighlight = Color.White,
    controlShade = Color(0xFFBCC9E0),
    successContainer = Color(0xFFBEFFDB),
    onSuccessContainer = Color(0xFF002113),
    warningContainer = Color(0xFFFFDDB8),
    onWarningContainer = Color(0xFF2A1700)
)

internal val DarkNeonColors = NeonColors(
    glass = Ice.copy(alpha = .10f),
    glassBorder = Ice.copy(alpha = .16f),
    solidOverlay = Color(0xFF151E3B),
    controlHighlight = Color(0xFF1D2850),
    controlShade = Color(0xFF060913),
    successContainer = Color(0xFF005236),
    onSuccessContainer = Color(0xFFBEFFDB),
    warningContainer = Color(0xFF653E00),
    onWarningContainer = Color(0xFFFFDDB8)
)

internal val LocalNeonColors = staticCompositionLocalOf { LightNeonColors }
