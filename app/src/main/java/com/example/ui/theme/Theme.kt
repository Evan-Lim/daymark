package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalIsDarkFocusTheme = staticCompositionLocalOf { false }

private val DaymarkLightColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = SageOnPrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = SageOnPrimaryContainer,
    secondary = EucalyptusSecondary,
    onSecondary = EucalyptusOnSecondary,
    secondaryContainer = EucalyptusSecondaryContainer,
    onSecondaryContainer = EucalyptusOnSecondaryContainer,
    tertiary = WarmSandTertiary,
    onTertiary = WarmSandOnTertiary,
    tertiaryContainer = WarmSandTertiaryContainer,
    onTertiaryContainer = WarmSandOnTertiaryContainer,
    background = PaperBackground,
    onBackground = CharcoalInk,
    surface = PaperSurface,
    onSurface = CharcoalInk,
    surfaceVariant = PaperSurfaceContainerLow,
    onSurfaceVariant = StoneMutedInk,
    surfaceContainerLowest = PaperSurfaceContainerLowest,
    surfaceContainerLow = PaperSurfaceContainerLow,
    surfaceContainer = PaperSurfaceContainer,
    surfaceContainerHigh = PaperSurfaceContainerHigh,
    surfaceContainerHighest = PaperSurfaceContainerHighest,
    outline = WarmOutline,
    outlineVariant = WarmHairline,
    error = TerracottaError,
    onError = TerracottaOnError,
    errorContainer = TerracottaErrorContainer,
    onErrorContainer = TerracottaOnErrorContainer,
    scrim = CharcoalInk
)

private val DaymarkDarkColorScheme = darkColorScheme(
    primary = DarkSagePrimary,
    onPrimary = DarkSageOnPrimary,
    primaryContainer = DarkSagePrimaryContainer,
    onPrimaryContainer = DarkSageOnPrimaryContainer,
    secondary = DarkEucalyptusSecondary,
    onSecondary = DarkEucalyptusOnSecondary,
    secondaryContainer = DarkEucalyptusSecondaryContainer,
    onSecondaryContainer = DarkEucalyptusOnSecondaryContainer,
    tertiary = DarkWarmSandTertiary,
    onTertiary = DarkWarmSandOnTertiary,
    tertiaryContainer = DarkWarmSandTertiaryContainer,
    onTertiaryContainer = DarkWarmSandOnTertiaryContainer,
    background = DarkCharcoalBackground,
    onBackground = DarkWarmInk,
    surface = DarkCharcoalSurface,
    onSurface = DarkWarmInk,
    surfaceVariant = DarkCharcoalSurfaceLow,
    onSurfaceVariant = DarkStoneMutedInk,
    surfaceContainerLowest = DarkCharcoalSurfaceLowest,
    surfaceContainerLow = DarkCharcoalSurfaceLow,
    surfaceContainer = DarkCharcoalSurfaceContainer,
    surfaceContainerHigh = DarkCharcoalSurfaceHigh,
    surfaceContainerHighest = DarkCharcoalSurfaceHighest,
    outline = DarkWarmOutline,
    outlineVariant = DarkWarmHairline,
    error = DarkTerracottaError,
    onError = DarkTerracottaOnError,
    errorContainer = DarkTerracottaErrorContainer,
    onErrorContainer = DarkTerracottaOnErrorContainer,
    scrim = DarkCharcoalSurfaceLowest
)

// Crisp, low-radius compact geometry across the entire app
val DaymarkShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

@Composable
fun DaymarkTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) DaymarkDarkColorScheme else DaymarkLightColorScheme
    CompositionLocalProvider(LocalIsDarkFocusTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            typography = DaymarkTypography,
            shapes = DaymarkShapes,
            content = content
        )
    }
}
