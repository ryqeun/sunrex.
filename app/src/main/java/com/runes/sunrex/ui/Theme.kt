package com.runes.sunrex.ui

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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

/**
 * Sunrex's own voice: Archivo Black (OFL, licence in the font file), cut down to English letters, digits and signs (7 KB);
 * other letters come from the phone. Loaded by Android itself: Compose's font loader adds 16 KB of code. If it can't be
 * read, the phone's own font stands in: the ring screen must open whatever happens.
 */
private fun loadLoud(c: Context): FontFamily = try {
    FontFamily(android.graphics.Typeface.createFromAsset(c.assets, "loud.ttf"))
} catch (_: RuntimeException) {
    FontFamily.Default
}

/** The loud face, for text whose size isn't in the type scale. */
val Loud: FontFamily?
    @Composable get() = MaterialTheme.typography.displayLarge.fontFamily

private val Base = Typography()
private fun sunrexType(loud: FontFamily) = Base.copy(
    displayLarge = Base.displayLarge.loud(loud, (-1.5).sp),
    displayMedium = Base.displayMedium.loud(loud, (-1).sp),
    displaySmall = Base.displaySmall.loud(loud, (-0.5).sp),
    headlineLarge = Base.headlineLarge.loud(loud),
    headlineMedium = Base.headlineMedium.loud(loud),
    headlineSmall = Base.headlineSmall.loud(loud),
    titleLarge = Base.titleLarge.loud(loud),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.Bold)
)

private fun TextStyle.loud(face: FontFamily, spacing: TextUnit = (-0.3).sp) = copy(fontFamily = face, fontWeight = FontWeight.Black, letterSpacing = spacing)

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
    val size = fontSize.capped()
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
        fontFamily = Loud,
        fontWeight = FontWeight.Black,
        letterSpacing = (-1).sp
    )
}

/** For type that is already huge: grows with the phone's font size up to 130%, then stays, so it can't push buttons off the screen. */
@Composable
fun TextUnit.capped(): TextUnit = this * minOf(1f, MAX_BIG_SCALE / androidx.compose.ui.platform.LocalDensity.current.fontScale)

private const val MAX_BIG_SCALE = 1.3f

@Composable
fun SunrexTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val type = remember { sunrexType(loadLoud(context)) }
    MaterialTheme(colorScheme = SunrexDark, typography = type, shapes = SunrexShapes, content = content)
}
