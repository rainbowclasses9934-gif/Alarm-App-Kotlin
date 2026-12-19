package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = DawnAmber,
    onPrimary = Color(0xFF1E1400),
    primaryContainer = DawnAmberDark,
    onPrimaryContainer = DawnAmberLight,
    secondary = DawnCoral,
    onSecondary = Color(0xFF331105),
    secondaryContainer = DawnCoralDark,
    onSecondaryContainer = Color(0xFFFFD6C8),
    tertiary = HorizonTeal,
    onTertiary = Color(0xFF002533),
    tertiaryContainer = HorizonTealDark,
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = ObsidianBg,
    onBackground = CreamText,
    surface = ObsidianSurface,
    onSurface = CreamText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = CreamTextMuted,
    surfaceContainerLowest = Color(0xFF080C18),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2B3A66),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = Color(0xFFF87171),
    onError = Color(0xFF3C0004)
)

private val LightColorScheme = lightColorScheme(
    primary = LightBluePrimary,
    onPrimary = PureWhite,
    primaryContainer = LightBlueContainer,
    onPrimaryContainer = LightBlueOnContainer,
    secondary = LightRedSecondary,
    onSecondary = PureWhite,
    secondaryContainer = LightRedContainer,
    onSecondaryContainer = LightRedOnContainer,
    tertiary = LightEmeraldTertiary,
    onTertiary = PureWhite,
    tertiaryContainer = LightEmeraldContainer,
    onTertiaryContainer = LightEmeraldOnContainer,
    background = LightCanvasBg,
    onBackground = LightInkText,
    surface = PureWhite,
    onSurface = LightInkText,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightInkMuted,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = PureWhite,
    surfaceContainer = PureWhite,
    surfaceContainerHigh = LightSurfaceMuted,
    surfaceContainerHighest = LightSurfaceHigh,
    outline = LightBorderStrong,
    outlineVariant = LightBorder,
    error = LightRedSecondary,
    onError = PureWhite
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun shouldUseDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun PrabhatTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = shouldUseDarkTheme(themeMode)
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
