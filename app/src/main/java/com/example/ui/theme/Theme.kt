package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppColorTheme

private val StealthBlackColorScheme = darkColorScheme(
    primary = Color(0xFFE8EAEF),
    onPrimary = OledBlack,
    primaryContainer = Color(0xFF23252C),
    onPrimaryContainer = Color(0xFFF5F7FA),
    secondary = Color(0xFFB4BAC6),
    onSecondary = OledBlack,
    secondaryContainer = Color(0xFF1B1D23),
    onSecondaryContainer = Color(0xFFE2E6EE),
    tertiary = Color(0xFF34D399),
    onTertiary = OledBlack,
    tertiaryContainer = Color(0xFF0B261C),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = OledBlack,
    onBackground = Color(0xFFF5F6F8),
    surface = Color(0xFF08080A),
    onSurface = Color(0xFFF5F6F8),
    surfaceVariant = Color(0xFF111114),
    onSurfaceVariant = Color(0xFF9EA2AD),
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF09090B),
    surfaceContainer = Color(0xFF121216),
    surfaceContainerHigh = Color(0xFF1A1A20),
    surfaceContainerHighest = Color(0xFF24242C),
    outline = Color(0xFF292932),
    outlineVariant = Color(0xFF18181E),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val ObsidianCobaltColorScheme = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF11264D),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF00101A),
    secondaryContainer = Color(0xFF0B2A3C),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFF34D399),
    onTertiary = OledBlack,
    tertiaryContainer = Color(0xFF0B261C),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = OledBlack,
    onBackground = PlatinumText,
    surface = Color(0xFF070A12),
    onSurface = PlatinumText,
    surfaceVariant = Color(0xFF0F1524),
    onSurfaceVariant = Color(0xFF9AA5BA),
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF080C15),
    surfaceContainer = Color(0xFF101726),
    surfaceContainerHigh = Color(0xFF172136),
    surfaceContainerHighest = Color(0xFF202E4A),
    outline = Color(0xFF22304A),
    outlineVariant = Color(0xFF141D2E),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val ObsidianEmeraldColorScheme = darkColorScheme(
    primary = Color(0xFF10B981),
    onPrimary = Color(0xFF00150E),
    primaryContainer = Color(0xFF0A2E22),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF00150E),
    secondaryContainer = Color(0xFF0F2B21),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFFF5C76B),
    onTertiary = Color(0xFF1A1200),
    tertiaryContainer = Color(0xFF2B2210),
    onTertiaryContainer = Color(0xFFFDE68A),
    background = OledBlack,
    onBackground = PlatinumText,
    surface = Color(0xFF060D0A),
    onSurface = PlatinumText,
    surfaceVariant = Color(0xFF0D1914),
    onSurfaceVariant = Color(0xFF98ACA3),
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF070F0C),
    surfaceContainer = Color(0xFF0E1B16),
    surfaceContainerHigh = Color(0xFF152720),
    surfaceContainerHighest = Color(0xFF1D352C),
    outline = Color(0xFF1E332A),
    outlineVariant = Color(0xFF12211B),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val ObsidianAmethystColorScheme = darkColorScheme(
    primary = Color(0xFFA855F7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B1247),
    onPrimaryContainer = Color(0xFFF3E8FF),
    secondary = Color(0xFFC4B5FD),
    onSecondary = Color(0xFF140826),
    secondaryContainer = Color(0xFF22173B),
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF00101A),
    tertiaryContainer = Color(0xFF0C2A3B),
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = OledBlack,
    onBackground = PlatinumText,
    surface = Color(0xFF0A0712),
    onSurface = PlatinumText,
    surfaceVariant = Color(0xFF140F22),
    onSurfaceVariant = Color(0xFFA79EB8),
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF0C0915),
    surfaceContainer = Color(0xFF151024),
    surfaceContainerHigh = Color(0xFF1E1733),
    surfaceContainerHighest = Color(0xFF292045),
    outline = Color(0xFF2D2247),
    outlineVariant = Color(0xFF1B142C),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val ObsidianGoldColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = OledBlack,
    primaryContainer = Color(0xFF2E2412),
    onPrimaryContainer = Color(0xFFF8E5BE),
    secondary = Color(0xFFF2D7A0),
    onSecondary = OledBlack,
    secondaryContainer = Color(0xFF262014),
    onSecondaryContainer = Color(0xFFFBF0D9),
    tertiary = EmeraldAvailable,
    onTertiary = OledBlack,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    background = OledBlack,
    onBackground = PlatinumText,
    surface = Color(0xFF0B0A07),
    onSurface = PlatinumText,
    surfaceVariant = Color(0xFF15130E),
    onSurfaceVariant = Color(0xFFACA69B),
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF0D0C09),
    surfaceContainer = Color(0xFF16140F),
    surfaceContainerHigh = Color(0xFF211E16),
    surfaceContainerHighest = Color(0xFF2D281E),
    outline = Color(0xFF302B20),
    outlineVariant = Color(0xFF1D1A13),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val ObsidianTealColorScheme = darkColorScheme(
    primary = Color(0xFF14B8A6),
    onPrimary = Color(0xFF001412),
    primaryContainer = Color(0xFF0A2E2B),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF191000),
    secondaryContainer = Color(0xFF2D2109),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFF60A5FA),
    onTertiary = Color(0xFF001026),
    tertiaryContainer = Color(0xFF102442),
    onTertiaryContainer = Color(0xFFDBEAFE),
    background = OledBlack,
    onBackground = PlatinumText,
    surface = Color(0xFF060D0F),
    onSurface = PlatinumText,
    surfaceVariant = Color(0xFF0D191D),
    onSurfaceVariant = Color(0xFF97ABB0),
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF071012),
    surfaceContainer = Color(0xFF0E1B20),
    surfaceContainerHigh = Color(0xFF16272E),
    surfaceContainerHighest = Color(0xFF1E353E),
    outline = Color(0xFF1E333B),
    outlineVariant = Color(0xFF122026),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val MidnightSlateColorScheme = darkColorScheme(
    primary = Color(0xFF6366F1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E2257),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFFF472B6),
    onSecondary = Color(0xFF210614),
    secondaryContainer = Color(0xFF3A1429),
    onSecondaryContainer = Color(0xFFFCE7F3),
    tertiary = Color(0xFF34D399),
    onTertiary = OledBlack,
    tertiaryContainer = Color(0xFF0B261C),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF11192E),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF18233D),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF080D1A),
    surfaceContainerLow = Color(0xFF111A2F),
    surfaceContainer = Color(0xFF17223B),
    surfaceContainerHigh = Color(0xFF1F2D4D),
    surfaceContainerHighest = Color(0xFF283A61),
    outline = Color(0xFF2E3F66),
    outlineVariant = Color(0xFF1D2945),
    error = ErrorCoral,
    onError = OledBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val ObsidianRubyColorScheme = darkColorScheme(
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

fun colorSchemeForTheme(theme: AppColorTheme): ColorScheme = when (theme) {
    AppColorTheme.STEALTH_BLACK -> StealthBlackColorScheme
    AppColorTheme.OBSIDIAN_COBALT -> ObsidianCobaltColorScheme
    AppColorTheme.OBSIDIAN_EMERALD -> ObsidianEmeraldColorScheme
    AppColorTheme.OBSIDIAN_AMETHYST -> ObsidianAmethystColorScheme
    AppColorTheme.OBSIDIAN_GOLD -> ObsidianGoldColorScheme
    AppColorTheme.OBSIDIAN_TEAL -> ObsidianTealColorScheme
    AppColorTheme.MIDNIGHT_SLATE -> MidnightSlateColorScheme
    AppColorTheme.OBSIDIAN_RUBY -> ObsidianRubyColorScheme
}

val StreamAtlasShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun StreamAtlasTheme(
    colorTheme: AppColorTheme = AppColorTheme.DEFAULT,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = colorSchemeForTheme(colorTheme),
        typography = StreamAtlasTypography,
        shapes = StreamAtlasShapes,
        content = content
    )
}
