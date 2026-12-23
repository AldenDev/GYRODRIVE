package com.gyrodrive.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object GdColors {
    val Background = Color(0xFF0B0E14)
    val Surface = Color(0xFF151A23)
    val SurfaceHigh = Color(0xFF1E2531)
    val Accent = Color(0xFFFF4D2E)
    val Cyan = Color(0xFF00E5FF)
    val Good = Color(0xFF3DDC84)
    val Warn = Color(0xFFFFB020)
    val Bad = Color(0xFFFF5252)
    val TextDim = Color(0xFF9AA4B5)
}

private val DarkScheme = darkColorScheme(
    primary = GdColors.Accent,
    onPrimary = Color.White,
    secondary = GdColors.Cyan,
    onSecondary = Color.Black,
    background = GdColors.Background,
    onBackground = Color(0xFFE8ECF3),
    surface = GdColors.Surface,
    onSurface = Color(0xFFE8ECF3),
    surfaceVariant = GdColors.SurfaceHigh,
    onSurfaceVariant = GdColors.TextDim,
    error = GdColors.Bad,
)

@Composable
fun GyroDriveTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, content = content)
}
