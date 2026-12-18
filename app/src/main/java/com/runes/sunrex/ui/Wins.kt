package com.runes.sunrex.ui

import android.content.Context
import com.runes.sunrex.alarm.DeviceStorage
import com.runes.sunrex.alarm.WallClock
import java.time.Instant
import java.time.ZoneId

/**
 * D6: mornings won (a real alarm's mission solved), for the home screen's pat on the back. UI only: nothing on the
 * alarm path reads it, and any failure here is swallowed so it can never get in the way of a ring.
 */
object Wins {
    private const val PREFS = "wins"
    private const val LAST = "last_at"
    private const val DAY = "day"
    private const val STREAK = "streak"

    data class State(val lastAt: Long, val streak: Int)

    private fun day(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    fun record(c: Context, at: Long = WallClock.now()) {
        runCatching {
            val p = DeviceStorage.prefs(c, PREFS)
            val today = day(at)
            val last = p.getLong(DAY, Long.MIN_VALUE)
            val streak = when (last) {
                today -> p.getInt(STREAK, 1)
                today - 1 -> p.getInt(STREAK, 0) + 1
                else -> 1
            }
            p.edit().putLong(LAST, at).putLong(DAY, today).putInt(STREAK, streak).apply()
        }
    }

    /** The current run of mornings in a row; 0 once a day was skipped. */
    fun read(c: Context, now: Long = WallClock.now()): State = runCatching {
        val p = DeviceStorage.prefs(c, PREFS)
        val alive = p.getLong(DAY, Long.MIN_VALUE) >= day(now) - 1
        State(p.getLong(LAST, 0), if (alive) p.getInt(STREAK, 0) else 0)
    }.getOrDefault(State(0, 0))
}
