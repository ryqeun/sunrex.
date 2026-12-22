package com.runes.sunrex.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The mission's keys are cut with it: it must work at every size, also the zero of a first layout pass, and stay inside its bounds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InkShapeTest {
    @Test
    fun staysInsideItsBoundsAtEverySize() {
        for (cut in 0..12) {
            for (w in listOf(0f, 1f, 7f, 48f, 300f, 2000f)) {
                for (h in listOf(0f, 1f, 9f, 52f, 180f, 1500f)) {
                    val b = InkShape(22.dp, cut).createOutline(Size(w, h), LayoutDirection.Ltr, Density(3f)).bounds
                    assertTrue("cut $cut at $w x $h: $b", b.left >= -0.01f && b.top >= -0.01f && b.right <= w + 0.01f && b.bottom <= h + 0.01f)
                }
            }
        }
    }
}
