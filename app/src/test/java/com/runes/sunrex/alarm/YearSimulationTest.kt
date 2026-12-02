package com.runes.sunrex.alarm

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Plays every repeat pattern forward for a year, ring by ring, the way the app does
 * (each ring schedules the next one from "now" = the ring time), across DST in four zones.
 */
class YearSimulationTest {
    private val zones = listOf("Asia/Dhaka", "America/New_York", "Europe/London", "Australia/Sydney").map(ZoneId::of)

    // Includes times inside DST gaps/overlaps for these zones (01:30, 02:30) and the edges of the day.
    private val times = listOf(
        LocalTime.of(0, 0),
        LocalTime.of(1, 30),
        LocalTime.of(2, 30),
        LocalTime.of(3, 0),
        LocalTime.of(7, 0),
        LocalTime.of(12, 45),
        LocalTime.of(23, 59)
    )

    private fun allowed(days: Int, d: LocalDate) = days == 0 || days and (1 shl (d.dayOfWeek.value - 1)) != 0

    /** The instant a wall-clock time maps to: in a gap, java.time moves it forward by the gap; in an overlap, the earlier one. */
    private fun expectedInstant(d: LocalDate, t: LocalTime, z: ZoneId) = d.atTime(t).atZone(z).toInstant()

    @Test
    fun everyPatternEveryZoneForAYear() {
        var rings = 0
        for (zone in zones) {
            for (time in times) {
                for (days in 0..127) {
                    var now = ZonedDateTime.of(LocalDate.of(2026, 1, 1).atStartOfDay(), zone)
                    val end = now.plusDays(365)
                    var lastDate: LocalDate? = null
                    while (true) {
                        val ms = AlarmScheduler.nextTrigger(time.hour, time.minute, days, now)
                        val ring = Instant.ofEpochMilli(ms).atZone(zone)
                        if (ring.isAfter(end)) break
                        val where = "zone=$zone time=$time days=$days ring=$ring"
                        // 1) always strictly in the future
                        assertTrue("not after now: $where", ring.isAfter(now))
                        // 2) right instant for that calendar day (exact minute, or the DST-shifted minute)
                        val day = sequenceOf(ring.toLocalDate(), ring.toLocalDate().minusDays(1))
                            .firstOrNull { expectedInstant(it, time, zone).toEpochMilli() == ms }
                            ?: fail("wrong minute: $where").let { return }
                        // 3) on an allowed day
                        assertTrue("not an allowed day: $where", allowed(days, day))
                        // 4) no skipped allowed day and no double fire since the previous ring
                        if (lastDate != null) {
                            assertTrue("double fire on $day: $where", day.isAfter(lastDate))
                            var d = lastDate.plusDays(1)
                            while (d.isBefore(day)) {
                                assertTrue("skipped $d: $where", !allowed(days, d))
                                d = d.plusDays(1)
                            }
                        }
                        lastDate = day
                        now = ring // the app schedules the next ring when this one starts
                        rings++
                        if (days == 0) break // a one-time alarm rings once
                    }
                }
            }
        }
        assertTrue("simulation ran: $rings rings", rings > 100_000)
    }

    @Test
    fun dstGapRingsOnceAfterTheGapAndOverlapRingsOnce() {
        val ny = ZoneId.of("America/New_York")
        // 2026-03-08: 02:30 doesn't exist in New York. Daily alarm at 02:30 rings at 03:30 EDT that day, once.
        var now = ZonedDateTime.of(LocalDate.of(2026, 3, 7).atTime(3, 0), ny)
        val r1 = Instant.ofEpochMilli(AlarmScheduler.nextTrigger(2, 30, 127, now)).atZone(ny)
        assertEquals(LocalDate.of(2026, 3, 8).atTime(3, 30), r1.toLocalDateTime())
        val r2 = Instant.ofEpochMilli(AlarmScheduler.nextTrigger(2, 30, 127, r1)).atZone(ny)
        assertEquals(LocalDate.of(2026, 3, 9).atTime(2, 30), r2.toLocalDateTime())
        // 2026-11-01: 01:30 happens twice. Ring at the first one only.
        now = ZonedDateTime.of(LocalDate.of(2026, 10, 31).atTime(12, 0), ny)
        val o1 = Instant.ofEpochMilli(AlarmScheduler.nextTrigger(1, 30, 127, now)).atZone(ny)
        assertEquals("2026-11-01T05:30:00Z", o1.toInstant().toString())
        val o2 = Instant.ofEpochMilli(AlarmScheduler.nextTrigger(1, 30, 127, o1)).atZone(ny)
        assertEquals(LocalDate.of(2026, 11, 2).atTime(1, 30), o2.toLocalDateTime())
    }
}
