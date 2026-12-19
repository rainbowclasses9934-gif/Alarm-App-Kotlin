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
    onPrimary = Color(0xFF2B1700),
    primaryContainer = DawnAmberDark,
    onPrimaryContainer = DawnAmberLight,
    secondary = DawnCoral,
    onSecondary = Color(0xFF331105),
    secondaryContainer = DawnCoralDark,
    onSecondaryContainer = Color(0xFFFFD6C8),
    tertiary = HorizonTeal,
    onTertiary = Color(0xFF002533),
    tertiaryContainer = HorizonTealDark,
    onTertiaryContainer = Color(0xFFC2EEFF),
    background = ObsidianBg,
    onBackground = CreamText,
    surface = ObsidianSurface,
    onSurface = CreamText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = CreamTextMuted,
    surfaceContainerLowest = Color(0xFF080C18),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2C3A62),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = StatusError,
    onError = Color(0xFF3C0004)
)

private val LightColorScheme = lightColorScheme(
    primary = LightAmberPrimary,
    onPrimary = Color.White,
    primaryContainer = LightAmberContainer,
    onPrimaryContainer = Color(0xFF3B1D00),
    secondary = LightCoralSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightCoralContainer,
    onSecondaryContainer = Color(0xFF3E1205),
    tertiary = LightTealTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LightTealContainer,
    onTertiaryContainer = Color(0xFF002330),
    background = IvoryBg,
    onBackground = InkText,
    surface = IvorySurface,
    onSurface = InkText,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9F3EA),
    surfaceContainer = IvorySurface,
    surfaceContainerHigh = IvorySurfaceVariant,
    surfaceContainerHighest = IvorySurfaceHigh,
    outline = IvoryOutline,
    outlineVariant = Color(0xFFDFD2C0),
    error = Color(0xFFB3261E),
    onError = Color.White
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PrabhatTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
