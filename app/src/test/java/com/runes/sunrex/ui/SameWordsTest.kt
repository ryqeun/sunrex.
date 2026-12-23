package com.runes.sunrex.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameWordsTest {
    @Test
    fun aLabelThatOnlyRepeatsTheDaysIsLeftOut() {
        assertTrue(sameWords("Weekend", "Weekends"))
        assertTrue(sameWords(" weekdays ", "Weekdays"))
        assertFalse(sameWords("Weekend run", "Weekends"))
        assertFalse(sameWords("Gym", "Every day"))
    }
}
