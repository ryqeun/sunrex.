package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * H2: the ring in progress, kept on disk (device-protected) until the mission is solved, the ring is snoozed, or the
 * long-ring cycle ends it. A reboot or force-stop mid-ring erases the ring guard's alarm too; then the ring resumes on
 * the next boot or app start, if still within [LongRing.MAX_AFTER_ALARM_MS] of the alarm time.
 */
object UnsolvedRing {
    private fun prefs(c: Context) = DeviceStorage.prefs(c, "unsolved_ring")

    fun save(c: Context, ring: Intent) {
        prefs(c).edit()
            .putLong("id", ring.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
            .putLong("at", ring.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
            .putString("label", ring.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty())
            .putString("sound", ring.getStringExtra(AlarmScheduler.EXTRA_SOUND))
            .putString("snooze", Snooze.from(ring).encode())
            .apply()
    }

    fun clear(c: Context) = prefs(c).edit().clear().apply()

    /** Starts the saved ring again if it's still due. [why]: "boot", "app start"… for the log. True if it rang. */
    fun resume(c: Context, why: String): Boolean {
        val p = prefs(c)
        if (!p.contains("at") || RingState.ringing.value) return false
        val id = p.getLong("id", 0)
        val at = p.getLong("at", 0)
        val since = System.currentTimeMillis() - at
        if (since !in 0 until LongRing.MAX_AFTER_ALARM_MS) {
            EventLog.add(c, "unsolved ring #$id not resumed after $why: ${since / 60_000} min after its time")
            clear(c)
            return false
        }
        val ring = Intent(c, RingService::class.java)
            .putExtra(AlarmScheduler.EXTRA_ID, id)
            .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)
            .putExtra(AlarmScheduler.EXTRA_LABEL, p.getString("label", "").orEmpty())
            .putExtra(AlarmScheduler.EXTRA_SOUND, p.getString("sound", null))
            .also { Snooze.parse(p.getString("snooze", null)).putInto(it) }
        return try {
            ContextCompat.startForegroundService(c, ring)
            EventLog.add(c, "RESUMING unsolved ring #$id after $why (${since / 60_000} min after its time)")
            true
        } catch (e: Exception) {
            EventLog.add(c, "could not resume unsolved ring #$id after $why: $e")
            false
        }
    }
}
