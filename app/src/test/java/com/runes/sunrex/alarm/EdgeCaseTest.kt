package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class EdgeCaseTest {
    private val utc = ZoneId.of("UTC")
    private fun at(s: String) = ZonedDateTime.of(LocalDateTime.parse(s), utc)
    private fun iso(ms: Long) = Instant.ofEpochMilli(ms).toString()

    @Test fun alarmForTheCurrentMinuteRingsTomorrow() = // set 07:00 at 07:00:30: that minute already started
        assertEquals("2026-12-03T07:00:00Z", iso(AlarmScheduler.nextTrigger(7, 0, 0, at("2026-12-02T07:00:30"))))

    @Test fun alarmForNextMinuteRingsToday() =
        assertEquals("2026-12-02T07:01:00Z", iso(AlarmScheduler.nextTrigger(7, 1, 0, at("2026-12-02T07:00:30"))))

    @Test fun clockMovedBackRingsAgainAtItsTime() { // rang at 07:00, user sets the clock back to 06:50
        assertEquals("2026-12-02T07:00:00Z", iso(AlarmScheduler.nextTrigger(7, 0, 127, at("2026-12-02T06:50"))))
    }

    @Test fun clockMovedForwardPastTheAlarmGoesToTheNextDay() =
        assertEquals("2026-12-03T07:00:00Z", iso(AlarmScheduler.nextTrigger(7, 0, 127, at("2026-12-02T09:00"))))

    @Test fun midnightCrossedWhileEditingUsesSaveTime() { // editor opened 23:59, saved 00:01 for a 00:05 alarm
        assertEquals("2026-12-03T00:05:00Z", iso(AlarmScheduler.nextTrigger(0, 5, 0, at("2026-12-03T00:01"))))
    }

    @Test fun skipChosenBeforeMidnightStillAppliesAfter() {
        val weekdays = 0b0011111
        val skip = AlarmScheduler.nextTrigger(7, 0, weekdays, at("2026-12-02T23:59")) // Thu 12-03 07:00
        assertEquals("2026-12-04T07:00:00Z", iso(AlarmScheduler.nextRing(7, 0, weekdays, skip, at("2026-12-03T00:01"))))
    }
}
