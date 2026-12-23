package com.runes.sunrex.alarm

import android.content.Context

/**
 * What happened to the last test alarms, for the test screen: measured by the app, except [Result.heard], which only the
 * user knows. UI only: nothing on the alarm path reads it, and a failure here is swallowed so it can't touch a ring.
 */
object TestLog {
    /** [lateMs] is how long after its time it started; [NEVER] when it didn't ring. */
    data class Result(val at: Long, val lateMs: Long, val shown: Boolean, val heard: Boolean? = null) {
        val rang get() = lateMs != NEVER
        val onTime get() = rang && lateMs <= RingStats.ON_TIME_MS
        val passed get() = onTime && shown && heard != false
    }

    const val NEVER = -1L
    const val KEPT = 5

    /** The backup ring comes a minute after the time: only then is a silent test a failed one. */
    const val GIVE_UP_MS = AlarmScheduler.BACKUP_DELAY_MS + 30_000L

    private const val ARMED = "armed"
    private const val LOG = "log"

    private fun prefs(c: Context) = DeviceStorage.prefs(c, "test_ring")

    fun armed(c: Context, at: Long) = prefs(c).edit().putLong(ARMED, at).apply()

    fun cancelled(c: Context) = prefs(c).edit().remove(ARMED).apply()

    /** The test's mission was solved. */
    fun passed(c: Context, dueAt: Long, startedAt: Long, shown: Boolean) {
        runCatching {
            val at = if (dueAt > 0) dueAt else prefs(c).getLong(ARMED, startedAt)
            add(c, Result(at, (startedAt - at).coerceAtLeast(0), shown))
        }
    }

    fun heard(c: Context, yes: Boolean) {
        val all = all(c)
        if (all.isNotEmpty()) save(c, listOf(all[0].copy(heard = yes)) + all.drop(1))
    }

    /** The time of a test that should have rung by now and hasn't, while its backup ring may still come; else 0. */
    fun overdue(c: Context, now: Long = WallClock.now()): Long = prefs(c).getLong(ARMED, 0).takeIf { it > 0 && now in it..it + GIVE_UP_MS } ?: 0

    /** Newest first. A test that came due and never rang is added here as failed. */
    fun read(c: Context, now: Long = WallClock.now()): List<Result> {
        val armed = prefs(c).getLong(ARMED, 0)
        val ringing = RingState.ringing.value && RingState.alarmId == AlarmScheduler.TEST_ID
        if (armed > 0 && now > armed + GIVE_UP_MS && !ringing) add(c, Result(armed, NEVER, false))
        return all(c)
    }

    private fun add(c: Context, r: Result) {
        save(c, (listOf(r) + all(c).filter { it.at != r.at }).take(KEPT))
        cancelled(c)
    }

    private fun save(c: Context, all: List<Result>) =
        prefs(c).edit().putString(LOG, all.joinToString(";") { "${it.at},${it.lateMs},${it.shown},${it.heard ?: ""}" }).apply()

    private fun all(c: Context): List<Result> = prefs(c).getString(LOG, null).orEmpty().split(';').mapNotNull { line ->
        val f = line.split(',')
        val at = f[0].toLongOrNull() ?: return@mapNotNull null
        Result(at, f.getOrNull(1)?.toLongOrNull() ?: NEVER, f.getOrNull(2) == "true", f.getOrNull(3)?.toBooleanStrictOrNull())
    }
}
