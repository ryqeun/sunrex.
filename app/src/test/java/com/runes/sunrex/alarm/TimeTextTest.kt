package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeTextTest {
    @Test
    fun ringsInRoundsUpAndSkipsZeroParts() {
        assertEquals("1 min", durationText(5_000))
        assertEquals("7 h 12 min", durationText((7 * 60 + 12) * 60_000L))
        assertEquals("1 d", durationText(24 * 60 * 60_000L))
        assertEquals("just past a day the minutes still count", "1 d 35 min", durationText((24 * 60 + 35) * 60_000L))
        assertEquals("1 d 2 h", durationText((26 * 60 + 35) * 60_000L))
        assertEquals("2 h", durationText(2 * 60 * 60_000L - 30_000))
    }

    @Test
    fun clockFollows12And24Hour() {
        assertEquals("07:05", clockText(7, 5, true))
        assertEquals("19:30", clockText(19, 30, true))
        assertEquals("7:30", clockText(19, 30, false).substringBefore(' '))
    }
}
