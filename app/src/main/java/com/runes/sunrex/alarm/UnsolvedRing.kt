package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent

/**
 * H2: the ring in progress, kept on disk (device-protected) until the mission is solved, the ring is snoozed, or the
 * long-ring cycle ends it. A reboot or force-stop mid-ring erases the ring guard's alarm too; then the ring resumes on
 * the next boot or app start, if still within [LongRing.MAX_AFTER_ALARM_MS] of the alarm time.
 */
object UnsolvedRing {
    private const val RESUME_IN_MS = 1_500L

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

    /**
     * Starts the saved ring again if it's still due. [why]: "boot", "app start"… for the log. True if it rang.
     * [now] is injectable (CORE-29) so tests can hit the window edges to the millisecond.
     */
    fun resume(
        c: Context,
        why: String,
        now: Long = System.currentTimeMillis(),
        evenIfRinging: Boolean = false, // CORE-33: a crash mid-ring, the process is about to die
        log: (String) -> Unit = { EventLog.add(c, it) }
    ): Boolean {
        val p = prefs(c)
        if (!p.contains("at") || (RingState.ringing.value && !evenIfRinging)) return false
        val id = p.getLong("id", 0)
        val at = p.getLong("at", 0)
        val since = now - at
        if (since !in 0 until LongRing.MAX_AFTER_ALARM_MS) {
            log("unsolved ring #$id not resumed after $why: ${since / 60_000} min after its time")
            clear(c)
            return false
        }
        val ring = Intent()
            .putExtra(AlarmScheduler.EXTRA_ID, id)
            .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)
            .putExtra(AlarmScheduler.EXTRA_LABEL, p.getString("label", "").orEmpty())
            .putExtra(AlarmScheduler.EXTRA_SOUND, p.getString("sound", null))
            .also { Snooze.parse(p.getString("snooze", null)).putInto(it) }
        // Through an alarm-clock alarm (the ring guard's), not a direct service start: a service started from a boot
        // broadcast may not open the ring screen; one started by an alarm-clock alarm may (S6, A3).
        RingGuard.arm(c, ring, RESUME_IN_MS)
        log("RESUMING unsolved ring #$id after $why (${since / 60_000} min after its time)")
        return true
    }
}
