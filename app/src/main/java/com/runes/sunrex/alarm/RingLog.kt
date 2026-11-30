package com.runes.sunrex.alarm

import android.content.Context

/** Remembers which alarm trigger has started ringing, so the backup knows to stay quiet. */
object RingLog {
    private fun prefs(c: Context) = c.getSharedPreferences("ring_log", Context.MODE_PRIVATE)

    fun markStarted(c: Context, id: Long, at: Long) =
        prefs(c).edit().putLong(id.toString(), at).commit()

    fun hasStarted(c: Context, id: Long, at: Long) =
        prefs(c).getLong(id.toString(), Long.MIN_VALUE) == at
}
