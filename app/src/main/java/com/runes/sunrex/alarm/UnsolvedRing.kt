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
    private const val MINUTE_MS = 60_000L

    private fun ceilMinutes(ms: Long) = (ms + MINUTE_MS - 1) / MINUTE_MS
    private const val QUEUE = "queue"
    private const val HANDED_OVER = "handed_over"

    private fun prefs(c: Context) = DeviceStorage.prefs(c, "unsolved_ring")

    fun save(c: Context, ring: Intent) {
        prefs(c).edit()
            .putLong("id", ring.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
            .putLong("at", ring.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
            .putString("label", ring.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty())
            .putString("sound", ring.getStringExtra(AlarmScheduler.EXTRA_SOUND))
            .putString("snooze", Snooze.from(ring).encode())
            .putLong("from", ring.getLongExtra(AlarmScheduler.EXTRA_COUNT_FROM, 0)) // L1: 0 = the alarm time
            .putBoolean(HANDED_OVER, false)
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
    fun restoreQueue(c: Context, starting: Intent, now: Long = WallClock.now()): List<Intent> {
        val p = prefs(c)
        val key = { i: Intent -> i.getLongExtra(AlarmScheduler.EXTRA_ID, 0) to i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) }
        val saved = listOfNotNull(saved(c)) + p.getString(QUEUE, null).orEmpty().lines().mapNotNull { decode(it) }
        val seen = mutableSetOf(key(starting))
        return saved.filter {
            now - it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) < LongRing.MAX_AFTER_ALARM_MS && seen.add(key(it)) &&
                !RingLog.isDone(c, key(it).first, key(it).second) // L1: solved just before the process died
        }
    }

    /** L1: takes the next alarm in [queue] that is still owed a ring, passing over any already solved or reported. */
    fun nextOwed(c: Context, queue: ArrayDeque<Intent>): Intent? {
        while (true) {
            val next = queue.removeFirstOrNull() ?: return null
            val id = next.getLongExtra(AlarmScheduler.EXTRA_ID, 0)
            if (!RingLog.isDone(c, id, next.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))) return next
            EventLog.add(c, "alarm #$id in line was already solved or reported missed: skipped")
        }
    }

    /** L1: this ring is going on or waiting in line (saved), so it isn't missed: it rings when its turn comes. */
    fun isWaiting(c: Context, id: Long, at: Long): Boolean {
        val key = id to at
        val k = { i: Intent -> i.getLongExtra(AlarmScheduler.EXTRA_ID, 0) to i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) }
        return (listOfNotNull(saved(c)) + prefs(c).getString(QUEUE, null).orEmpty().lines().mapNotNull { decode(it) }).any { k(it) == key }
    }

    /** A4: a new ring process starts with the alarms that were waiting in line when the last one died. */
    fun restoreInto(c: Context, queue: ArrayDeque<Intent>, starting: Intent) {
        reportStale(c, prefs(c).getString(QUEUE, null).orEmpty().lines().mapNotNull { decode(it) }, WallClock.now())
        val back = restoreQueue(c, starting)
        queue.addAll(back)
        saveQueue(c, queue) // also drops what was too late or already done
        if (back.isEmpty()) return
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
            .also { i -> p.getLong("from", 0).takeIf { it > 0 }?.let { i.putExtra(AlarmScheduler.EXTRA_COUNT_FROM, it) } }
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

    /**
     * L1: an alarm that waited in line until it was over 3 h late never rang: it gets its missed notice here, once
     * (it leaves the line right after), instead of vanishing with the line.
     */
    private fun reportStale(c: Context, waiting: List<Intent>, now: Long) {
        waiting.filter { now - it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) >= LongRing.MAX_AFTER_ALARM_MS }.forEach {
            val id = it.getLongExtra(AlarmScheduler.EXTRA_ID, 0)
            val at = it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)
            if (RingLog.hasStarted(c, id, at) || RingLog.isDone(c, id, at)) return@forEach
            val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
            val why = c.getString(com.runes.sunrex.R.string.why_unsolved)
            EventLog.add(c, "MISSED #$id at $time: waited in line behind an unsolved ring for 3 hours")
            RingStats.missed(c, id, at)
            MissedNotice.show(c, id, time, it.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty(), why)
            RingTrace.note(RingTrace.Kind.MISSED, id, at)
            RingLog.markDone(c, id, at)
            MissedCheck.reportedElsewhere(c, id, at)
        }
    }

    /** A4: an alarm that was waiting in line behind a ring too old to resume may still be due: it is resumed instead. */
    private fun handOver(c: Context, why: String, now: Long, evenIfRinging: Boolean, log: (String) -> Unit): Boolean {
        val all = prefs(c).getString(QUEUE, null).orEmpty().lines().mapNotNull { decode(it) }
        reportStale(c, all, now)
        // Under 3 h late, or "not due yet" because the clock was moved back after it was queued: still owed.
        val next = all.filter {
            now - it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) < LongRing.MAX_AFTER_ALARM_MS &&
                !RingLog.isDone(c, it.getLongExtra(AlarmScheduler.EXTRA_ID, 0), it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        }
        clear(c)
        if (next.isEmpty()) return false
        save(c, next.first())
        prefs(c).edit().putBoolean(HANDED_OVER, true).apply() // saved from the line: it hasn't rung yet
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
        now: Long = WallClock.now(),
        evenIfRinging: Boolean = false, // CORE-33: a crash mid-ring, the process is about to die
        log: (String) -> Unit = { EventLog.add(c, it) }
    ): Boolean {
        val p = prefs(c)
        if (!p.contains("at") || (RingState.ringing.value && !evenIfRinging)) return false
        val id = p.getLong("id", 0)
        val at = p.getLong("at", 0)
        val since = now - (p.getLong("from", 0).takeIf { it > 0 } ?: at) // L1: a clock-jump catch-up counts from its start
        val over = when {
            RingLog.isDone(c, id, at) -> "already solved or reported missed"

            // L1: a negative age means the clock was moved back during the ring: it was going on, so it resumes.
            since >= LongRing.MAX_AFTER_ALARM_MS -> "${since / 60_000} min after its time"

            else -> null
        }
        if (over != null) {
            log("unsolved ring #$id not resumed after $why: $over")
            // L1 (seed 4610442): a ring handed over from the line whose resume a force-stop erased never rang at all:
            // over 3 h late now, it gets its missed notice here, once, instead of vanishing with the saved ring.
            if (p.getBoolean(HANDED_OVER, false)) saved(c)?.let { reportStale(c, listOf(it), now) }
            return handOver(c, why, now, evenIfRinging, log)
        }
        val ring = saved(c) ?: return false
        // Through an alarm-clock alarm (the ring guard's), not a direct service start: a service started from a boot
        // broadcast may not open the ring screen; one started by an alarm-clock alarm may (S6, A3).
        RingGuard.arm(c, ring, RESUME_IN_MS)
        val age = if (since < 0) "clock moved back: ${ceilMinutes(-since)} min before its time" else "${since / 60_000} min after its time"
        log("RESUMING unsolved ring #$id after $why ($age)")
        return true
    }
}
