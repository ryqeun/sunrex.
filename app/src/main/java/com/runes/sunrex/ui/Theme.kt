package com.runes.sunrex.ui

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Every colour has one job, so a colour always means the same thing: [action] is what you press or have switched on,
 * [good] is a check that passed, [warn] is something to fix. Taken from the app icon: wine night, fire orange, cream
 * belly. [wall] is behind everything, [card] lies on it, [key] is what you press on a card, [well] is sunk into it,
 * [quiet] is a card that is switched off, [accent] is [action] as text (orange letters can't be read on cream, so light
 * has a burnt one). Contrast (WCAG) is checked by ThemeContrastTest. Keep [wall] in sync with res/values
 * (light) and values-night.
 */
internal data class Palette(
    val wall: Color,
    val card: Color,
    val key: Color,
    val well: Color,
    val quiet: Color,
    val ink: Color,
    val soft: Color,
    val line: Color,
    val action: Color,
    val onAction: Color,
    val accent: Color,
    val onAccent: Color,
    val good: Color,
    val warn: Color,
    val glow: Float,
    val ray: Color
)

internal val DarkPalette = Palette(
    wall = Color(0xFF1D080F),
    card = Color(0xFF38131F),
    key = Color(0xFF53202E),
    well = Color(0xFF14050A),
    quiet = Color(0xFF290D17),
    ink = Color(0xFFFFF1DF),
    soft = Color(0xFFD9BAB4),
    line = Color(0xFFA67C7A),
    action = Color(0xFFFFA227),
    onAction = Color(0xFF2B0B04),
    accent = Color(0xFFFFA227),
    onAccent = Color(0xFF2B0B04),
    good = Color(0xFF63D6A0),
    warn = Color(0xFFFF9384),
    glow = 0.55f,
    ray = Color(0xFFFF9A2E)
)

internal val LightPalette = Palette(
    wall = Color(0xFFFFF1DC),
    card = Color(0xFFFFFCF7),
    key = Color(0xFFFFE3BD),
    well = Color(0xFFF6E0C5),
    quiet = Color(0xFFF9E8D0),
    ink = Color(0xFF3A0A16),
    soft = Color(0xFF74474A),
    line = Color(0xFF9C7370),
    action = Color(0xFFFFA227),
    onAction = Color(0xFF2B0B04),
    accent = Color(0xFF9C3B00),
    onAccent = Color(0xFFFFFCF7),
    good = Color(0xFF0A6640),
    warn = Color(0xFFB3141E),
    glow = 0.8f,
    ray = Color(0xFFFFD14F)
)

private val LocalPalette = staticCompositionLocalOf { DarkPalette }

internal val Wall: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.wall
internal val Card: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.card
internal val Key: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.key
internal val Well: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.well
internal val Quiet: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.quiet
internal val Ink: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.ink
internal val Soft: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.soft
internal val Action: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.action
internal val OnAction: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.onAction
internal val Accent: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.accent
internal val Good: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.good
internal val Warn: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.warn
internal val RayLight: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.ray
internal val Glow: Float
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.glow

/** The icon's own wall and fire, the same in both modes: the ring screen and the glow behind Sunrex. */
internal val Wine = Color(0xFF731324)
internal val Fire = Color(0xFFFB8D22)
internal val Spark = Color(0xFFFFD14F)

// Every role is set, so darkColorScheme() is only the constructor here, for light too.
private fun scheme(p: Palette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.action,
    onPrimaryContainer = p.onAction,
    secondary = p.accent,
    onSecondary = p.onAccent,
    secondaryContainer = p.key,
    onSecondaryContainer = p.ink,
    tertiary = p.ink,
    onTertiary = p.wall,
    tertiaryContainer = p.action,
    onTertiaryContainer = p.onAction,
    background = p.wall,
    onBackground = p.ink,
    surface = p.wall,
    onSurface = p.ink,
    surfaceVariant = p.key,
    onSurfaceVariant = p.soft,
    surfaceContainerLowest = p.wall,
    surfaceContainerLow = p.card,
    surfaceContainer = p.card,
    surfaceContainerHigh = p.key,
    surfaceContainerHighest = p.card,
    inverseSurface = p.ink,
    inverseOnSurface = p.wall,
    inversePrimary = if (p == DarkPalette) LightPalette.accent else DarkPalette.accent,
    outline = p.line,
    outlineVariant = p.line, // Material draws button and chip borders with this one since 1.4: it must be visible
    error = p.warn,
    onError = p.wall,
    errorContainer = p.warn,
    onErrorContainer = p.wall,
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
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    bodyLarge = Base.bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = Base.bodyMedium.copy(letterSpacing = 0.sp),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
)

private fun TextStyle.loud(face: FontFamily, spacing: TextUnit = (-0.3).sp) = copy(fontFamily = face, fontWeight = FontWeight.Black, letterSpacing = spacing)

// Soft, chunky corners; buttons are always full pills.
private val SunrexShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(24.dp),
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

/** Light, dark, or whatever the phone does (the start). The ring screen never asks: it is always dark. */
object Looks {
    enum class Mode { PHONE, LIGHT, DARK }

    private const val PREFS = "look"
    var mode by mutableStateOf(Mode.PHONE)
        private set

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(c: Context) {
        val saved = runCatching { prefs(c).getString(PREFS, null) }.getOrNull()
        mode = Mode.entries.firstOrNull { it.name == saved } ?: Mode.PHONE
    }

    fun choose(c: Context, m: Mode) {
        mode = m
        prefs(c).edit().putString(PREFS, m.name).apply()
        // Android 12+ then also opens the app in the right colour, so there is no cream flash in a dark room.
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                c.getSystemService(UiModeManager::class.java).setApplicationNightMode(
                    when (m) {
                        Mode.PHONE -> UiModeManager.MODE_NIGHT_AUTO
                        Mode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                        Mode.DARK -> UiModeManager.MODE_NIGHT_YES
                    }
                )
            }
        }
    }

    @Composable
    fun dark(): Boolean = if (mode == Mode.PHONE) isSystemInDarkTheme() else mode == Mode.DARK
}

@Composable
fun SunrexTheme(dark: Boolean = Looks.dark(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val type = remember { sunrexType(loadLoud(context)) }
    val palette = if (dark) DarkPalette else LightPalette
    // The clock and battery up there need the opposite colour. Put back when a dark screen inside a light one closes.
    val view = LocalView.current
    DisposableEffect(dark) {
        val bars = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = !dark
        bars?.isAppearanceLightNavigationBars = !dark
        onDispose {
            if (before != null) {
                bars.isAppearanceLightStatusBars = before
                bars.isAppearanceLightNavigationBars = before
            }
        }
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = remember(dark) { scheme(palette) }, typography = type, shapes = SunrexShapes, content = content)
    }
}
