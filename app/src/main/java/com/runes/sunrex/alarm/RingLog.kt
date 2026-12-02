package com.runes.sunrex.alarm

import android.content.Context

/** Remembers which alarm trigger has started ringing, so the backup knows to stay quiet. */
object RingLog {
    private fun prefs(c: Context) = DeviceStorage.prefs(c, "ring_log") // readable before first unlock

    fun markStarted(c: Context, id: Long, at: Long) =
        prefs(c).edit().putLong(id.toString(), at).commit()

    fun hasStarted(c: Context, id: Long, at: Long) =
        prefs(c).getLong(id.toString(), Long.MIN_VALUE) == at
}
