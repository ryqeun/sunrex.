package com.runes.sunrex.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every text colour the app uses, on every surface it is used on: WCAG AA (4.5) for text, 3 for big text and controls. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun atLeast(min: Float, name: String, text: Color, on: Color) {
        val r = ratio(text.compositeOver(on), on)
        assertTrue("$name: $r", r >= min)
    }

    private fun check(mode: String, p: Palette) {
        val texts = mapOf("ink" to p.ink, "soft" to p.soft, "accent" to p.accent, "good" to p.good, "warn" to p.warn)
        val surfaces = mapOf("wall" to p.wall, "card" to p.card, "key" to p.key, "well" to p.well, "quiet" to p.quiet)
        for ((t, text) in texts) for ((s, surface) in surfaces) atLeast(4.5f, "$mode: $t on $s", text, surface)
        atLeast(4.5f, "$mode: on action", p.onAction, p.action)
        atLeast(4.5f, "$mode: on accent", p.onAccent, p.accent)
        atLeast(3f, "$mode: line on wall", p.line, p.wall)
        atLeast(3f, "$mode: line on card", p.line, p.card)
        atLeast(3f, "$mode: an alarm that is off", p.soft.copy(alpha = 0.7f), p.quiet)
    }

    @Test
    fun darkIsReadableEverywhere() = check("dark", DarkPalette)

    @Test
    fun lightIsReadableEverywhere() = check("light", LightPalette)

    @Test
    fun theRingScreenIsReadable() = atLeast(4.5f, "ink on wine", DarkPalette.ink, Wine)
}
