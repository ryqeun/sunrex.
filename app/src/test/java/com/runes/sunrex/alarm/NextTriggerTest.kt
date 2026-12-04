package com.runes.sunrex.alarm

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextTriggerTest {
    private val utc = ZoneId.of("UTC")
    private val ny = ZoneId.of("America/New_York")
    private fun at(s: String, zone: ZoneId = utc) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), zone)
    private fun instant(ms: Long) = Instant.ofEpochMilli(ms).toString()
    private val weekdays = 0b0011111

    @Test fun oneTimeLaterToday() = assertEquals("2026-12-02T07:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, 0, at("2026-12-02T06:00"))))

    @Test fun oneTimeAlreadyPassedGoesToTomorrow() = assertEquals("2026-12-03T07:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, 0, at("2026-12-02T08:00"))))

    @Test fun exactlyNowIsNotNow() = assertEquals("2026-12-03T07:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, 0, at("2026-12-02T07:00"))))

    @Test fun weekdaysSkipTheWeekend() = // Fri 2026-12-04 after the alarm -> Mon 2026-12-07
        assertEquals("2026-12-07T07:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, weekdays, at("2026-12-04T08:00"))))

    @Test fun singleRepeatDayCanBeAWeekAway() { // Wednesday only, asked on a Wednesday after it rang
        val wed = 1 shl 2
        assertEquals("2026-12-09T07:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, wed, at("2026-12-02T07:30"))))
    }

    @Test fun crossingMidnight() = assertEquals("2026-12-03T00:10:00Z", instant(AlarmScheduler.nextTrigger(0, 10, 0, at("2026-12-02T23:50"))))

    @Test fun dstSpringForwardMissingTimeRingsAfterTheGap() { // 02:30 doesn't exist on 2026-03-08 in New York
        val ms = AlarmScheduler.nextTrigger(2, 30, 0, at("2026-03-08T01:00", ny))
        assertEquals("2026-03-08T07:30:00Z", instant(ms)) // 03:30 EDT
    }

    @Test fun dstSpringForwardNormalTimeUsesNewOffset() =
        assertEquals("2026-03-08T11:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, 0, at("2026-03-08T01:00", ny))))

    @Test fun dstFallBackRingsOnce() { // 01:30 happens twice on 2026-11-01; ring the first one
        assertEquals("2026-11-01T05:30:00Z", instant(AlarmScheduler.nextTrigger(1, 30, 0, at("2026-11-01T00:00", ny))))
    }

    @Test fun timeZoneChangeKeepsWallClockTime() { // same 07:00 alarm, phone moved from UTC to Dhaka (UTC+6)
        val dhaka = ZoneId.of("Asia/Dhaka")
        assertEquals("2026-12-03T01:00:00Z", instant(AlarmScheduler.nextTrigger(7, 0, 0, at("2026-12-02T08:00", dhaka))))
    }

    @Test fun twelveAndTwentyFourHourDisplay() {
        assertEquals("00:05", clockText(0, 5, true))
        assertTrue(clockText(0, 5, false).startsWith("12:05"))
        assertTrue(clockText(12, 0, false).startsWith("12:00"))
        assertEquals("23:59", clockText(23, 59, true))
    }
}

class SkipNextTest {
    private fun at(s: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), ZoneId.of("UTC"))
    private val weekdays = 0b0011111

    @Test fun skippingMondayRingsTuesday() { // Sat 2026-12-05; next weekday ring is Mon 12-07, skipped -> Tue 12-08
        val now = at("2026-12-05T10:00")
        val monday = AlarmScheduler.nextTrigger(7, 0, weekdays, now)
        assertEquals("2026-12-08T07:00:00Z", Instant.ofEpochMilli(AlarmScheduler.nextRing(7, 0, weekdays, monday, now)).toString())
    }

    @Test fun staleSkipIsIgnored() { // a skip for a ring that already passed changes nothing
        val now = at("2026-12-05T10:00")
        val past = at("2026-12-01T07:00").toInstant().toEpochMilli()
        assertEquals(AlarmScheduler.nextTrigger(7, 0, weekdays, now), AlarmScheduler.nextRing(7, 0, weekdays, past, now))
    }

    @Test fun snoozeSlotsNeverCollide() { // CORE-20: own slot per alarm, far below real (> 0) and special (-1, -2) ids
        assertEquals(-1_000_001L, AlarmScheduler.snoozeId(1))
        assertEquals(-1_000_042L, AlarmScheduler.snoozeId(42))
    }

    @Test fun oneTimeAlarmsCannotBeSkipped() {
        val now = at("2026-12-05T06:00")
        val t = AlarmScheduler.nextTrigger(7, 0, 0, now)
        assertEquals(t, AlarmScheduler.nextRing(7, 0, 0, t, now))
    }
}
