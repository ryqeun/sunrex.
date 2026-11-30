package com.runes.sunrex.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Placeholder maroon until the owner supplies the exact hex (also in res/values/colors.xml).
val Maroon = Color(0xFF6B1E2E)
val MaroonDeep = Color(0xFF4E1521)
val MaroonLight = Color(0xFF82303F)
val Gold = Color(0xFFF5A623)
val Cream = Color(0xFFFFF4E6)

private val SunrexDark = darkColorScheme(
    primary = Gold,
    onPrimary = MaroonDeep,
    secondary = Gold,
    onSecondary = MaroonDeep,
    background = Maroon,
    onBackground = Cream,
    surface = Maroon,
    onSurface = Cream,
    surfaceVariant = MaroonLight,
    onSurfaceVariant = Cream,
    surfaceContainer = MaroonLight,
    surfaceContainerHigh = MaroonLight,
    surfaceContainerHighest = MaroonLight,
    outline = Cream.copy(alpha = 0.5f),
)

@Composable
fun SunrexTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SunrexDark, content = content)
}
