package com.anantyan.wavault.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Warm sage-paper curated brand palette for Light Mode (Emerald-Sage Vault)
internal val LightPrimary = Color(0xFF1B6B56)
internal val LightOnPrimary = Color(0xFFFFFFFF)
internal val LightPrimaryContainer = Color(0xFFC3EDE0)
internal val LightOnPrimaryContainer = Color(0xFF042119)

internal val LightSecondary = Color(0xFF476359)
internal val LightOnSecondary = Color(0xFFFFFFFF)
internal val LightSecondaryContainer = Color(0xFFCAE8DC)
internal val LightOnSecondaryContainer = Color(0xFF072017)

internal val LightTertiary = Color(0xFF3E6278)
internal val LightOnTertiary = Color(0xFFFFFFFF)
internal val LightTertiaryContainer = Color(0xFFC3E7FF)
internal val LightOnTertiaryContainer = Color(0xFF001E2E)

internal val LightError = Color(0xFFBA1A1A)
internal val LightOnError = Color(0xFFFFFFFF)
internal val LightErrorContainer = Color(0xFFFFDAD6)
internal val LightOnErrorContainer = Color(0xFF410002)

internal val LightBackground = Color(0xFFF6F8F5)
internal val LightOnBackground = Color(0xFF171D1A)
internal val LightSurface = Color(0xFFF6F8F5)
internal val LightOnSurface = Color(0xFF171D1A)
internal val LightOnSurfaceVariant = Color(0xFF3F4944)
internal val LightOutline = Color(0xFF6F7A74)
internal val LightOutlineVariant = Color(0xFFBEC9C3)

internal val LightSurfaceDim = Color(0xFFD6DCD7)
internal val LightSurfaceBright = Color(0xFFF6F8F5)
internal val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
internal val LightSurfaceContainerLow = Color(0xFFF0F4F0)
internal val LightSurfaceContainer = Color(0xFFEAEFE9)
internal val LightSurfaceContainerHigh = Color(0xFFE3E9E3)
internal val LightSurfaceContainerHighest = Color(0xFFDCE3DC)

// Soft charcoal-green curated brand palette for Dark Mode (rich emerald-teal outgoing bubble)
internal val DarkPrimary = Color(0xFF83D5BC)
internal val DarkOnPrimary = Color(0xFF00382B)
internal val DarkPrimaryContainer = Color(0xFF0F4E3F)
internal val DarkOnPrimaryContainer = Color(0xFFD3F7EA)

internal val DarkSecondary = Color(0xFFAECDC0)
internal val DarkOnSecondary = Color(0xFF1A352C)
internal val DarkSecondaryContainer = Color(0xFF314B42)
internal val DarkOnSecondaryContainer = Color(0xFFCAE8DC)

internal val DarkTertiary = Color(0xFFA6CBE4)
internal val DarkOnTertiary = Color(0xFF083448)
internal val DarkTertiaryContainer = Color(0xFF254A60)
internal val DarkOnTertiaryContainer = Color(0xFFC3E7FF)

internal val DarkError = Color(0xFFFFB4AB)
internal val DarkOnError = Color(0xFF690005)
internal val DarkErrorContainer = Color(0xFF93000A)
internal val DarkOnErrorContainer = Color(0xFFFFDAD6)

internal val DarkBackground = Color(0xFF101412)
internal val DarkOnBackground = Color(0xFFDFE4DF)
internal val DarkSurface = Color(0xFF101412)
internal val DarkOnSurface = Color(0xFFDFE4DF)
internal val DarkOnSurfaceVariant = Color(0xFFBDC9C2)
internal val DarkOutline = Color(0xFF88938D)
internal val DarkOutlineVariant = Color(0xFF3E4944)

internal val DarkSurfaceDim = Color(0xFF101412)
internal val DarkSurfaceBright = Color(0xFF363B38)
internal val DarkSurfaceContainerLowest = Color(0xFF0B0F0D)
internal val DarkSurfaceContainerLow = Color(0xFF181D1A)
internal val DarkSurfaceContainer = Color(0xFF1C211E)
internal val DarkSurfaceContainerHigh = Color(0xFF262C28)
internal val DarkSurfaceContainerHighest = Color(0xFF313733)

internal val WaVaultLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
)

internal val WaVaultDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
)
