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

    private const val DAYS = "days"
    private const val TOTAL = "total"
    private const val BEST = "best"
    private const val KEPT = 60

    /** [days]: epoch day to seconds from ring to solved, for the last [KEPT] mornings won. */
    data class State(val lastAt: Long, val streak: Int, val best: Int = streak, val total: Int = 0, val days: Map<Long, Int> = emptyMap())

    private fun day(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    fun record(c: Context, at: Long = WallClock.now(), tookMs: Long = 0) {
        runCatching {
            val p = DeviceStorage.prefs(c, PREFS)
            val today = day(at)
            val last = p.getLong(DAY, Long.MIN_VALUE)
            val streak = when (last) {
                today -> p.getInt(STREAK, 1)
                today - 1 -> p.getInt(STREAK, 0) + 1
                else -> 1
            }
            val days = days(p.getString(DAYS, null))
            val first = today !in days // the first alarm of a day is the one that counts
            val took = (tookMs / 1000).coerceIn(0, 3 * 60 * 60L).toInt()
            val kept = (if (first) days + (today to took) else days).toSortedMap().entries.toList().takeLast(KEPT)
            p.edit().putLong(LAST, at).putLong(DAY, today).putInt(STREAK, streak).putInt(BEST, maxOf(streak, p.getInt(BEST, 0)))
                .putInt(TOTAL, p.getInt(TOTAL, 0) + if (first) 1 else 0)
                .putString(DAYS, kept.joinToString(",") { "${it.key}:${it.value}" }).apply()
        }
    }

    /** The current run of mornings in a row; 0 once a day was skipped. */
    fun read(c: Context, now: Long = WallClock.now()): State = runCatching {
        val p = DeviceStorage.prefs(c, PREFS)
        val alive = p.getLong(DAY, Long.MIN_VALUE) >= day(now) - 1
        val streak = if (alive) p.getInt(STREAK, 0) else 0
        State(p.getLong(LAST, 0), streak, maxOf(streak, p.getInt(BEST, 0)), p.getInt(TOTAL, 0), days(p.getString(DAYS, null)))
    }.getOrDefault(State(0, 0))

    private fun days(s: String?): Map<Long, Int> = s.orEmpty().split(',').mapNotNull { e ->
        val f = e.split(':')
        val d = f[0].toLongOrNull() ?: return@mapNotNull null
        d to (f.getOrNull(1)?.toIntOrNull() ?: 0)
    }.toMap()
}
