package com.runes.sunrex.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    outlineVariant = Outline, // Material draws button and chip borders with this one since 1.4: it must be visible
    error = ErrorPink,
    onError = OnErrorPink,
    errorContainer = ErrorPink,
    onErrorContainer = OnErrorPink,
    scrim = Color.Black
)

// One type scale for the whole app: heavy, tight headlines (a loud dino, not a settings app), calm body text.
// Times are poster-sized on purpose: the time is the thing you came to read.
private val Base = Typography()
private val SunrexType = Base.copy(
    displayLarge = Base.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp),
    displayMedium = Base.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displaySmall = Base.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    headlineLarge = Base.headlineLarge.copy(fontWeight = FontWeight.Black),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.Black),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.Bold)
)

// Chunky corners, like the art's thick outline.
private val SunrexShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/** The time of an alarm: "7:00" big, "AM" small beside it. Works for 24 h ("07:00") and 12 h ("7:00 AM"). */
@Composable
fun BigTime(text: String, fontSize: TextUnit, color: Color, modifier: Modifier = Modifier) {
    // The time is already poster-sized: past 130% font it stops growing, so "10:30" never breaks across lines.
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val size = if (scale > MAX_TIME_SCALE) fontSize * (MAX_TIME_SCALE / scale) else fontSize
    val digits = text.takeWhile { !it.isLetter() }.trim()
    val suffix = text.drop(digits.length).trim()
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append(digits)
            if (suffix.isNotEmpty()) {
                pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = size * 0.36f, fontWeight = FontWeight.Bold))
                append(" $suffix")
                pop()
            }
        },
        modifier,
        color = color,
        fontSize = size,
        lineHeight = size * 1.05f,
        fontWeight = FontWeight.Black,
        letterSpacing = (-1).sp
    )
}

private const val MAX_TIME_SCALE = 1.3f

@Composable
fun SunrexTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SunrexDark, typography = SunrexType, shapes = SunrexShapes, content = content)
}
