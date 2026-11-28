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
    primary = PulsePrimaryDark,
    onPrimary = PulseOnPrimaryDark,
    primaryContainer = PulsePrimaryContainerDark,
    onPrimaryContainer = PulseOnPrimaryContainerDark,
    secondary = PulseSecondaryDark,
    onSecondary = PulseOnSecondaryDark,
    secondaryContainer = PulseSecondaryContainerDark,
    onSecondaryContainer = PulseOnSecondaryContainerDark,
    tertiary = PulseTertiaryDark,
    onTertiary = PulseOnTertiaryDark,
    tertiaryContainer = PulseTertiaryContainerDark,
    onTertiaryContainer = PulseOnTertiaryContainerDark,
    background = PulseBackgroundDark,
    onBackground = PulseOnBackgroundDark,
    surface = PulseSurfaceDark,
    onSurface = PulseOnSurfaceDark,
    surfaceVariant = PulseSurfaceVariantDark,
    onSurfaceVariant = PulseOnSurfaceVariantDark,
    outline = PulseOutlineDark,
    error = PulseErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = PulsePrimaryLight,
    onPrimary = PulseOnPrimaryLight,
    primaryContainer = PulsePrimaryContainerLight,
    onPrimaryContainer = PulseOnPrimaryContainerLight,
    secondary = PulseSecondaryLight,
    onSecondary = PulseOnSecondaryLight,
    secondaryContainer = PulseSecondaryContainerLight,
    onSecondaryContainer = PulseOnSecondaryContainerLight,
    tertiary = PulseTertiaryLight,
    onTertiary = PulseOnTertiaryLight,
    tertiaryContainer = PulseTertiaryContainerLight,
    onTertiaryContainer = PulseOnTertiaryContainerLight,
    background = PulseBackgroundLight,
    onBackground = PulseOnBackgroundLight,
    surface = PulseSurfaceLight,
    onSurface = PulseOnSurfaceLight,
    surfaceVariant = PulseSurfaceVariantLight,
    onSurfaceVariant = PulseOnSurfaceVariantLight,
    outline = PulseOutlineLight,
    error = PulseErrorLight
)

val PulseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PulseChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = PulseShapes,
        content = content
    )
}
