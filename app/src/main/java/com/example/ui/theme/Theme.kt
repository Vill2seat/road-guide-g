package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightBrandColorScheme = lightColorScheme(
    primary = FigmaPrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = FigmaMintContainer,
    onPrimaryContainer = BrandMoveGreenDark,
    secondary = BrandSignalLime,
    onSecondary = BrandMoveGreenDark,
    secondaryContainer = FigmaMintSegmentBg,
    onSecondaryContainer = FigmaPrimaryGreen,
    tertiary = BrandOrange,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5DC),
    onTertiaryContainer = Color(0xFF6B1D00),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = FigmaDividerColor
)

private val DarkBrandColorScheme = darkColorScheme(
    primary = BrandSignalLime,
    onPrimary = BrandMoveGreenDark,
    primaryContainer = BrandMoveGreenCard,
    onPrimaryContainer = BrandSignalLime,
    secondary = BrandIce,
    onSecondary = BrandMoveGreenDark,
    secondaryContainer = BrandMoveGreenCardLight,
    onSecondaryContainer = BrandIce,
    tertiary = BrandOrange,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF5A1E07),
    onTertiaryContainer = Color(0xFFFFD4C4),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E523A)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkBrandColorScheme else LightBrandColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
