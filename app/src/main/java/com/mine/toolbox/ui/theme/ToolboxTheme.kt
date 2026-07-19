package com.mine.toolbox.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF07111B)
val Surface = Color(0xFF0B1822)
val SurfaceBorder = Color(0xFF173A3D)
val Primary = Color(0xFF52E4CF)
val PrimarySoft = Color(0xFF79E9C9)
val StatusLocal = Color(0xFF9BD851)
val TextPrimary = Color(0xFFF6F7F8)
val TextSecondary = Color(0xFF9AA3AE)

private val ToolboxDarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = Background,
    secondary = PrimarySoft,
    onSecondary = Background,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    outline = SurfaceBorder,
)

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ToolboxDarkColorScheme,
        content = content,
    )
}
