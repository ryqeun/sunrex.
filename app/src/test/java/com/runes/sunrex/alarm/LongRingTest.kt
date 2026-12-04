package com.runes.sunrex.alarm

import com.runes.sunrex.alarm.LongRing.Phase
import org.junit.Assert.assertEquals
import org.junit.Test

/** O1: 30 min continuous, then 5 min on in every 10 min, ends 3 h after the alarm or on a flat battery. */
class LongRingTest {
    private fun min(m: Double) = (m * 60_000).toLong()
    private fun at(m: Double, low: Boolean = false) = LongRing.phase(min(m), min(m), low)

    @Test
    fun firstThirtyMinutesAlwaysRing() {
        listOf(0.0, 10.0, 29.9).forEach { assertEquals("minute $it", Phase.RING, at(it, low = true)) }
        assertEquals(Phase.RING, LongRing.phase(min(29.0), min(200.0), batteryLow = true)) // late ring: still 30 min
    }

    @Test
    fun thenPausesAndReRingsFiveMinutesEveryTen() {
        mapOf(
            30.0 to Phase.PAUSE,
            34.9 to Phase.PAUSE,
            35.0 to Phase.RING,
            39.9 to Phase.RING,
            40.0 to Phase.PAUSE,
            45.0 to Phase.RING,
            60.0 to Phase.PAUSE,
            179.0 to Phase.RING
        )
            .forEach { (m, p) -> assertEquals("minute $m", p, at(m)) }
    }

    @Test
    fun endsThreeHoursAfterTheAlarmOrOnALowBattery() {
        assertEquals(Phase.END_TIME, at(180.0))
        assertEquals(Phase.END_BATTERY, at(31.0, low = true))
        assertEquals(Phase.END_TIME, LongRing.phase(min(40.0), min(180.0), batteryLow = false)) // restarted ring, alarm 3 h ago
    }

    @Test
    fun cycleCountsFromTheAlarmOnlyWhenOnTimeOrRestarted() {
        val now = min(100.0)
        assertEquals(now - min(1.0), LongRing.origin(now, now - min(1.0), restarted = false))
        assertEquals(now, LongRing.origin(now, now - min(50.0), restarted = false)) // late ring: full 30 min from now
        assertEquals(now - min(50.0), LongRing.origin(now, now - min(50.0), restarted = true)) // app died mid-ring
        assertEquals(now, LongRing.origin(now, 0, restarted = false))
    }

    @Test
    fun originBoundaries() { // CORE-20: mutants that survived at the edges of "on time"
        val now = min(100.0)
        assertEquals(now, LongRing.origin(now, now, restarted = false)) // alarm time is now: counts from it (same value)
        assertEquals(now - 1, LongRing.origin(now, now - 1, restarted = false))
        assertEquals(now - 119_999, LongRing.origin(now, now - 119_999, restarted = false)) // just under 2 min late
        assertEquals(now, LongRing.origin(now, now - 120_000, restarted = false)) // 2 min late: from now
        assertEquals(now, LongRing.origin(now, now + 1, restarted = true)) // alarm time in the future: from now
        assertEquals(1L, LongRing.origin(now, 1, restarted = true)) // smallest real alarm time
        assertEquals(now, LongRing.origin(now, 0, restarted = true)) // no alarm time
    }
}
