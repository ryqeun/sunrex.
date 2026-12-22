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

    @Test
    fun textIsReadableEverywhere() {
        for ((n, s) in mapOf("night" to Night, "ray" to Ray, "card" to Maroon, "key" to MaroonLight, "deep" to MaroonDeep)) {
            atLeast(4.5f, "cream on $n", Cream, s)
            atLeast(4.5f, "gold on $n", Gold, s)
            atLeast(4.5f, "soft on $n", Soft, s)
        }
        atLeast(4.5f, "on gold", MaroonDeep, Gold)
        atLeast(3f, "an alarm that is off", Soft.copy(alpha = 0.7f), Ray)
    }
}
