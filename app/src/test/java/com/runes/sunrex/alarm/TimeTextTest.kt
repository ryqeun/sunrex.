package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeTextTest {
    @Test
    fun ringsInRoundsUpAndSkipsZeroParts() {
        assertEquals("Rings in 1 min.", ringsIn(5_000))
        assertEquals("Rings in 7 h 12 min.", ringsIn((7 * 60 + 12) * 60_000L))
        assertEquals("Rings in 1 d.", ringsIn(24 * 60 * 60_000L))
        assertEquals("Rings in 2 h.", ringsIn(2 * 60 * 60_000L - 30_000))
    }

    @Test
    fun clockFollows12And24Hour() {
        assertEquals("07:05", clockText(7, 5, true))
        assertEquals("19:30", clockText(19, 30, true))
        assertEquals("7:30", clockText(19, 30, false).substringBefore(' '))
    }
}
