package com.runes.sunrex.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// D2 brand palette (always dark). Keep in sync with res/values/colors.xml.
// Contrast (WCAG): cream on maroon 10.5, cream on cards 8.5, gold on maroon 5.6, gold on cards 4.6,
// maroon-deep on gold 7.1, outline on maroon 4.7 / on cards 3.9, error on maroon 6.7 / on cards 5.1.
val Maroon = Color(0xFF6B1E2E)
val MaroonDeep = Color(0xFF4E1521)
val MaroonLight = Color(0xFF7C2B3A) // cards and keys: the lightest maroon where gold text still passes 4.5:1
val Gold = Color(0xFFF5A623)
val Cream = Color(0xFFFFF4E6)
val Brown = Color(0xFF3A1A12) // outlines in the art; decorative dividers only (too dark for text on maroon)
private val Outline = Color(0xFFC49E9C) // cream at 60% on maroon, as a solid colour
private val ErrorPink = Color(0xFFFFB4AB)
private val OnErrorPink = Color(0xFF690005)

private val SunrexDark = darkColorScheme(
    primary = Gold,
    onPrimary = MaroonDeep,
    primaryContainer = Gold,
    onPrimaryContainer = MaroonDeep,
    secondary = Gold,
    onSecondary = MaroonDeep,
    secondaryContainer = MaroonLight,
    onSecondaryContainer = Cream,
    tertiary = Cream,
    onTertiary = MaroonDeep,
    background = Maroon,
    onBackground = Cream,
    surface = Maroon,
    onSurface = Cream,
    surfaceVariant = MaroonLight,
    onSurfaceVariant = Cream,
    surfaceContainerLowest = MaroonDeep,
    surfaceContainerLow = MaroonLight,
    surfaceContainer = MaroonLight,
    surfaceContainerHigh = MaroonLight,
    surfaceContainerHighest = MaroonLight,
    inverseSurface = Cream,
    inverseOnSurface = MaroonDeep,
    inversePrimary = Maroon,
    outline = Outline,
    outlineVariant = Brown,
    error = ErrorPink,
    onError = OnErrorPink,
    errorContainer = ErrorPink,
    onErrorContainer = OnErrorPink,
    scrim = Color.Black
)

@Composable
fun SunrexTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SunrexDark, content = content)
}
