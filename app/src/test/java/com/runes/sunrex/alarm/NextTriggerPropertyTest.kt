package com.runes.sunrex.alarm

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CORE-18: seeded random property test of the next-ring time. 20 000 cases over every zone the JDK knows, "now" in
 * 2026–2045, any repeat mask and any hour:minute. The seed is in every failure message; rerun with
 * `-Dsunrex.seed=<seed>` to reproduce. DST rule (CORE-17, RELIABILITY): a wall time that doesn't exist that day (spring
 * gap) rings moved forward by the gap length (02:30 -> 03:30 for a one-hour gap); a wall time that happens twice
 * (autumn overlap) rings at the first one, once.
 */
class NextTriggerPropertyTest {
    private val seed = System.getProperty("sunrex.seed")?.toLong() ?: 20261204L
    private val zones = ZoneId.getAvailableZoneIds().sorted().map(ZoneId::of)
    private val from = LocalDateTime.of(2026, 1, 1, 0, 0).toEpochSecond(java.time.ZoneOffset.UTC)
    private val to = LocalDateTime.of(2045, 12, 31, 23, 59).toEpochSecond(java.time.ZoneOffset.UTC)

    private fun allowed(days: Int, d: LocalDate) = days == 0 || days and (1 shl (d.dayOfWeek.value - 1)) != 0

    @Test
    fun nextRingInvariants() {
        val rnd = Random(seed)
        repeat(CASES) { n ->
            val zone = zones[rnd.nextInt(zones.size)]
            val now = Instant.ofEpochSecond(rnd.nextLong(from, to), rnd.nextLong(0, 1_000_000_000L)).atZone(zone)
            val days = rnd.nextInt(0, ALL_DAYS + 1)
            val h = rnd.nextInt(0, 24)
            val m = rnd.nextInt(0, 60)
            check(now, h, m, days, "seed=$seed case=$n zone=$zone now=$now at=$h:$m days=$days")
        }
    }

    private fun check(now: ZonedDateTime, h: Int, m: Int, days: Int, where: String) {
        val zone = now.zone
        val ms = AlarmScheduler.nextTrigger(h, m, days, now)
        val ring = Instant.ofEpochMilli(ms).atZone(zone)
        assertTrue("not after now: $where ring=$ring", ring.isAfter(now))
        assertTrue("more than 7 days + 1 h ahead: $where ring=$ring", ms - now.toInstant().toEpochMilli() <= WEEK_PLUS_HOUR_MS)
        // The calendar day this ring belongs to: the wall time asked on that day (or, in a gap, moved by the gap).
        val day = sequenceOf(ring.toLocalDate(), ring.toLocalDate().minusDays(1)).firstOrNull { d ->
            val local = d.atTime(h, m)
            val exists = zone.rules.getValidOffsets(local).isNotEmpty()
            local.atZone(zone).toInstant().toEpochMilli() == ms &&
                (exists || ring.toLocalTime() != local.toLocalTime()) // gap: never the asked (non-existent) wall time
        }
        assertTrue("not the asked wall time (nor its DST-moved one): $where ring=$ring", day != null)
        day!!
        if (zone.rules.getValidOffsets(day.atTime(h, m)).isNotEmpty()) {
            assertTrue("wall time changed: $where ring=$ring", ring.hour == h && ring.minute == m)
        }
        assertTrue("not an allowed weekday: $where ring=$ring day=$day", allowed(days, day))
        // Re-computing from the ring instant (what the app does when it rings) gives the next occurrence.
        val next = Instant.ofEpochMilli(AlarmScheduler.nextTrigger(h, m, days, ring)).atZone(zone)
        assertTrue("same occurrence again: $where ring=$ring next=$next", next.isAfter(ring))
        val nextDay = sequenceOf(next.toLocalDate(), next.toLocalDate().minusDays(1))
            .first { d -> d.atTime(h, m).atZone(zone).toInstant() == next.toInstant() }
        assertTrue("next ring not on a later day: $where ring=$ring next=$next", nextDay.isAfter(day))
    }

    private companion object {
        const val CASES = 20_000
        const val ALL_DAYS = 127
        const val WEEK_PLUS_HOUR_MS = (7 * 24 + 1) * 3_600_000L
    }
}
