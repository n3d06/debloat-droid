package io.github.n3d06.debloatdroid.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Neutral greys with a pale blue accent, the same on every phone whatever its wallpaper.
// Keep background in step with window_background in colors.xml.

private val LightColors = lightColorScheme(
    primary = Color(0xFF585E6C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE2F2),
    onPrimaryContainer = Color(0xFF414753),
    secondary = Color(0xFF5D5E62),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E2E7),
    onSecondaryContainer = Color(0xFF46474B),
    tertiary = Color(0xFF685C50),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF1E0CF),
    onTertiaryContainer = Color(0xFF4F4539),
    background = Color(0xFFFBF9FA),
    onBackground = Color(0xFF1B1B1D),
    surface = Color(0xFFFBF9FA),
    onSurface = Color(0xFF1B1B1D),
    surfaceVariant = Color(0xFFE4E2E3),
    onSurfaceVariant = Color(0xFF474648),
    outline = Color(0xFF78767A),
    outlineVariant = Color(0xFFC8C6C7),
    surfaceTint = Color(0xFF585E6C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F3F4),
    surfaceContainer = Color(0xFFEFEDEE),
    surfaceContainerHigh = Color(0xFFE9E7E8),
    surfaceContainerHighest = Color(0xFFE4E2E3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC0C6D6),
    onPrimary = Color(0xFF2A303C),
    primaryContainer = Color(0xFF414753),
    onPrimaryContainer = Color(0xFFDCE2F2),
    secondary = Color(0xFFC6C6CB),
    onSecondary = Color(0xFF2F3034),
    secondaryContainer = Color(0xFF46474B),
    onSecondaryContainer = Color(0xFFE3E2E7),
    tertiary = Color(0xFFD4C4B4),
    onTertiary = Color(0xFF382F24),
    tertiaryContainer = Color(0xFF4F4539),
    onTertiaryContainer = Color(0xFFF1E0CF),
    background = Color(0xFF131315),
    onBackground = Color(0xFFE4E2E3),
    surface = Color(0xFF131315),
    onSurface = Color(0xFFE4E2E3),
    surfaceVariant = Color(0xFF474648),
    onSurfaceVariant = Color(0xFFC8C6C7),
    outline = Color(0xFF929093),
    outlineVariant = Color(0xFF474648),
    surfaceTint = Color(0xFFC0C6D6),
    surfaceContainerLowest = Color(0xFF0E0E10),
    surfaceContainerLow = Color(0xFF1B1B1D),
    surfaceContainer = Color(0xFF1F1F21),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF353537),
)

@Composable
fun DebloatDroidTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
