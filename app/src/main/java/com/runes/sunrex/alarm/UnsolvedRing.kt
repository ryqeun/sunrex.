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
    private const val QUEUE = "queue"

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
     * A4 (issue #9): alarms waiting behind the ring, saved next to it so they still ring after the process dies.
     * One line per alarm: id, time, snooze, sound and label (label last: it may hold any text but a newline).
     */
    fun saveQueue(c: Context, queue: Collection<Intent>) {
        val lines = queue.joinToString("\n") { encode(it) }
        prefs(c).edit().apply { if (queue.isEmpty()) remove(QUEUE) else putString(QUEUE, lines) }.apply()
    }

    /**
     * What a freshly started ring service puts back in line: the saved queue plus a saved ring that isn't [starting]
     * (another alarm's ring reached the new process first), minus anything over 3 h past its time.
     */
    fun restoreQueue(c: Context, starting: Intent, now: Long = System.currentTimeMillis()): List<Intent> {
        val p = prefs(c)
        val key = { i: Intent -> i.getLongExtra(AlarmScheduler.EXTRA_ID, 0) to i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) }
        val saved = listOfNotNull(saved(c)) + p.getString(QUEUE, null).orEmpty().lines().mapNotNull { decode(it) }
        val seen = mutableSetOf(key(starting))
        return saved.filter { now - it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) < LongRing.MAX_AFTER_ALARM_MS && seen.add(key(it)) }
    }

    /** A4: a new ring process starts with the alarms that were waiting in line when the last one died. */
    fun restoreInto(c: Context, queue: ArrayDeque<Intent>, starting: Intent) {
        val back = restoreQueue(c, starting)
        if (back.isEmpty()) return
        queue.addAll(back)
        saveQueue(c, queue)
        EventLog.add(c, "restored ${back.size} alarm(s) waiting in line: ${back.joinToString { "#" + it.getLongExtra(AlarmScheduler.EXTRA_ID, 0) }}")
    }

    private fun saved(c: Context): Intent? {
        val p = prefs(c)
        if (!p.contains("at")) return null
        return Intent()
            .putExtra(AlarmScheduler.EXTRA_ID, p.getLong("id", 0))
            .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, p.getLong("at", 0))
            .putExtra(AlarmScheduler.EXTRA_LABEL, p.getString("label", "").orEmpty())
            .putExtra(AlarmScheduler.EXTRA_SOUND, p.getString("sound", null))
            .also { Snooze.parse(p.getString("snooze", null)).putInto(it) }
    }

    private fun encode(i: Intent) = listOf(
        i.getLongExtra(AlarmScheduler.EXTRA_ID, 0).toString(),
        i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0).toString(),
        Snooze.from(i).encode().replace(',', ';'),
        i.getStringExtra(AlarmScheduler.EXTRA_SOUND).orEmpty().replace("\t", "").replace("\n", ""),
        i.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty().replace("\n", " ")
    ).joinToString("\t")

    private fun decode(line: String): Intent? {
        val f = line.split('\t', limit = 5).takeIf { it.size == 5 } ?: return null
        val id = f[0].toLongOrNull() ?: return null
        val at = f[1].toLongOrNull() ?: return null
        return Intent()
            .putExtra(AlarmScheduler.EXTRA_ID, id)
            .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)
            .putExtra(AlarmScheduler.EXTRA_LABEL, f[4])
            .putExtra(AlarmScheduler.EXTRA_SOUND, f[3].ifEmpty { null })
            .also { Snooze.parse(f[2].replace(';', ',')).putInto(it) }
    }

    /** A4: an alarm that was waiting in line behind a ring too old to resume may still be due: it is resumed instead. */
    private fun handOver(c: Context, why: String, now: Long, evenIfRinging: Boolean, log: (String) -> Unit): Boolean {
        val next = prefs(c).getString(QUEUE, null).orEmpty().lines().mapNotNull { decode(it) }
            .filter { now - it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) in 0 until LongRing.MAX_AFTER_ALARM_MS }
        clear(c)
        if (next.isEmpty()) return false
        save(c, next.first())
        saveQueue(c, next.drop(1))
        return resume(c, why, now, evenIfRinging, log)
    }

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
            return handOver(c, why, now, evenIfRinging, log)
        }
        val ring = saved(c) ?: return false
        // Through an alarm-clock alarm (the ring guard's), not a direct service start: a service started from a boot
        // broadcast may not open the ring screen; one started by an alarm-clock alarm may (S6, A3).
        RingGuard.arm(c, ring, RESUME_IN_MS)
        log("RESUMING unsolved ring #$id after $why (${since / 60_000} min after its time)")
        return true
    }
}
