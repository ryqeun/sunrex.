package com.runes.sunrex.alarm

import android.content.Context

/** Remembers which alarm trigger has started ringing, so the backup knows to stay quiet. */
object RingLog {
    private fun prefs(c: Context) = DeviceStorage.prefs(c, "ring_log") // readable before first unlock

    // apply(): in-memory at once (the backup check reads it), written to disk in the background.
    // If the write were ever lost, the worst case is an extra backup ring: fails safe.
    fun markStarted(c: Context, id: Long, at: Long) = prefs(c).edit().putLong(id.toString(), at).apply()

    fun hasStarted(c: Context, id: Long, at: Long) = prefs(c).getLong(id.toString(), Long.MIN_VALUE) == at

    /**
     * L1: the mission was solved (or snoozed) for this ring. Written at once (commit), before the ring stops, so a
     * process that dies in between can't bring the same ring back after a restart. The last few times are kept:
     * a clock moved back can bring an earlier time of the same alarm round again.
     */
    fun markDone(c: Context, id: Long, at: Long): Boolean {
        val p = prefs(c)
        val kept = doneTimes(c, id).filter { it != at }.takeLast(DONE_KEPT - 1) + at
        return p.edit().putString("done_$id", kept.joinToString(",")).commit()
    }

    fun isDone(c: Context, id: Long, at: Long) = at in doneTimes(c, id)

    private fun doneTimes(c: Context, id: Long): List<Long> = (prefs(c).all["done_$id"] as? String).orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    private const val DONE_KEPT = 8
}
