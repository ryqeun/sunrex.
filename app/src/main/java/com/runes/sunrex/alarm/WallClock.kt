package com.runes.sunrex.alarm

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The phone's wall clock, read in one place by the alarm path. The app never moves it; the ring lifecycle property
 * test (L1) does, to change the clock and time zone the way a user or the network can.
 */
object WallClock {
    @Volatile internal var source: () -> Long = System::currentTimeMillis

    fun now(): Long = source()

    fun zoned(): ZonedDateTime = Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault())
}
