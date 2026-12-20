package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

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

val DaymarkShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DaymarkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DaymarkLightColorScheme,
        typography = DaymarkTypography,
        shapes = DaymarkShapes,
        content = content
    )
}
