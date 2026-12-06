package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StreamAtlasOledColorScheme = darkColorScheme(
    primary = RubyPrimary,
    onPrimary = Color.White,
    primaryContainer = RubyContainer,
    onPrimaryContainer = OnRubyContainer,
    secondary = ChampagneGold,
    onSecondary = OledBlack,
    secondaryContainer = ChampagneContainer,
    onSecondaryContainer = OnChampagneContainer,
    tertiary = EmeraldAvailable,
    onTertiary = OledBlack,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    background = OledBlack,
    onBackground = PlatinumText,
    surface = ObsidianSurface,
    onSurface = PlatinumText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SilverSecondary,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF222634),
    outline = HairlineBorder,
    outlineVariant = HairlineSubtle,
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

val StreamAtlasShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun StreamAtlasTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StreamAtlasOledColorScheme,
        typography = StreamAtlasTypography,
        shapes = StreamAtlasShapes,
        content = content
    )
}
