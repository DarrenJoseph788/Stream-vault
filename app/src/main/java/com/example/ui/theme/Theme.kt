package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AppleTvDarkColorScheme = darkColorScheme(
    primary = ApplePureWhite,
    onPrimary = AppleObsidian,
    primaryContainer = AppleElevated,
    onPrimaryContainer = AppleTextPrimary,
    secondary = AppleBlue,
    onSecondary = ApplePureWhite,
    secondaryContainer = AppleModalSurface,
    onSecondaryContainer = AppleTextPrimary,
    tertiary = AppleMint,
    onTertiary = AppleObsidian,
    background = AppleObsidian,
    onBackground = AppleTextPrimary,
    surface = AppleCardSurface,
    onSurface = AppleTextPrimary,
    surfaceVariant = AppleModalSurface,
    onSurfaceVariant = AppleTextSecondary,
    outline = AppleFrostedBorder,
    outlineVariant = AppleHairline,
    error = AppleRed,
    onError = ApplePureWhite
)

val StreamVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StreamVaultTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AppleTvDarkColorScheme,
        typography = StreamVaultTypography,
        shapes = StreamVaultShapes,
        content = content
    )
}
