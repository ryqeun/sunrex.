package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import android.os.SystemClock
import java.text.DateFormat
import java.util.Date

/**
 * Run at every re-arm: each armed ring that came due and never rang either rings now (a catch-up, A2 / L1) or gets
 * exactly one missed notice. A ring that rang, waits in line, or was already solved or reported is left alone.
 */
internal class MissedCheck(private val context: Context, private val rebooted: Boolean, private val erased: Boolean) {
    private val prefs = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val now = WallClock.now()

    fun run(cause: String?) {
        val p = prefs
        // A2: where the wall clock would be without any clock change since the last arming (same boot only).
        val armedElapsed = p.getLong(AlarmScheduler.ARMED_ELAPSED, Long.MAX_VALUE)
        val realNow = p.getLong(AlarmScheduler.ARMED_AT, 0) + (SystemClock.elapsedRealtime() - armedElapsed)
        val clockMoved = clockCause(cause) && !rebooted && p.contains(AlarmScheduler.ARMED_ELAPSED)
        p.all.keys.filter { it.startsWith(AlarmScheduler.AT) }.forEach { key ->
            val id = key.removePrefix(AlarmScheduler.AT).toLongOrNull() ?: return@forEach
            val at = p.getLong(key, 0)
            when {
                handled(id, at) -> if (RingLog.isDone(context, id, at) && now >= at) p.edit().remove(key).apply()

                // L1: due but not started yet: the re-arm after this replaces its ring and backup with the next
                // time, so it rings now on its own slot (skipped if the original gets there first).
                now in at until at + LATE_MS -> catchUp(id, at, cause ?: "re-arm")

                now < at -> Unit

                // The clock jumped past it: by real time it isn't late, so it rings now (once, with the mission).
                clockMoved && realNow < at + LATE_MS -> catchUp(id, at, cause!!, countFrom = now)

                else -> {
                    report(id, at, cause, "")
                    p.edit().remove(key).apply()
                }
            }
        }
        reportCatchUpsThatNeverRang(cause)
    }

    /** Rang, waits in line to ring, or was solved or reported already (L1: the clock may have brought it back). */
    private fun handled(id: Long, at: Long) = RingLog.hasStarted(context, id, at) || UnsolvedRing.isWaiting(context, id, at) || RingLog.isDone(context, id, at)

    /** [countFrom]: where the 3 h ring limit counts from (the moved clock's now: by real time it is on time). */
    private fun catchUp(id: Long, at: Long, cause: String, countFrom: Long = at) {
        try {
            armCatchUp(id, at, countFrom)
            // L1: saved, so a force-stop or reboot before it rings still ends in a ring or a missed notice.
            prefs.edit().putString("$CATCH_UP$id", "$at,$now").apply()
            val time = DateFormat.getDateTimeInstance().format(Date(at))
            EventLog.add(
                context,
                if (clockCause(cause)) {
                    "clock moved past #$id (due $time, $cause): ringing it now"
                } else {
                    "due #$id (at $time) not ringing yet at a re-arm ($cause): ringing it now"
                }
            )
        } catch (e: SecurityException) {
            EventLog.add(context, "FAILED to ring #$id after the clock moved: $e")
        }
    }

    /** A2: ring [id] (due at [at]) in a moment, on its own slot so re-arming its next time can't replace it. */
    private fun armCatchUp(id: Long, at: Long, countFrom: Long) {
        val p = prefs
        context.getSystemService(AlarmManager::class.java).setAlarmClock(
            AlarmManager.AlarmClockInfo(WallClock.now() + AlarmScheduler.CATCH_UP_IN_MS, AlarmScheduler.showIntent(context)),
            AlarmScheduler.pending(
                context,
                id,
                AlarmReceiver.ACTION_CATCH_UP,
                at,
                p.getString("${AlarmScheduler.LABEL}$id", "").orEmpty(),
                sound = p.getString("${AlarmScheduler.SOUND}$id", null) ?: Sounds.DEFAULT.id,
                snooze = Snooze.parse(p.getString("${AlarmScheduler.SNZ}$id", null)),
                countFrom = countFrom
            )!!
        )
    }

    /** A catch-up that never started ringing (erased by a force-stop or reboot) is reported once. */
    private fun reportCatchUpsThatNeverRang(cause: String?) {
        prefs.all.keys.filter { it.startsWith(CATCH_UP) }.forEach { key ->
            val id = key.removePrefix(CATCH_UP).toLongOrNull()
            val saved = prefs.getString(key, null).orEmpty().split(",").mapNotNull { it.toLongOrNull() }
            val at = saved.getOrElse(0) { 0L }
            val armedAt = saved.getOrElse(1) { 0L }
            when {
                id == null || at == 0L || handled(id, at) -> prefs.edit().remove(key).apply()

                now in armedAt until armedAt + LATE_MS -> Unit

                // on its way

                else -> {
                    report(id, at, cause, " (catch-up never rang)")
                    prefs.edit().remove(key).apply()
                }
            }
        }
    }

    private fun report(id: Long, at: Long, cause: String?, note: String) {
        val why = AlarmScheduler.missedWhy(context, rebooted, cause, erased)
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
        EventLog.add(context, "MISSED #$id at $time$note: $why")
        RingStats.missed(context, id, at)
        MissedNotice.show(context, id, time, prefs.getString("${AlarmScheduler.LABEL}$id", "").orEmpty(), why)
        RingTrace.note(RingTrace.Kind.MISSED, id, at)
        RingLog.markDone(context, id, at) // reported: a late ring for it must not follow
    }

    companion object {
        private const val CATCH_UP = "cu_"
        private const val LATE_MS = AlarmScheduler.BACKUP_DELAY_MS + 60_000

        private fun clockCause(cause: String?) = cause == "TIME_SET" || cause == "TIMEZONE_CHANGED"

        /** Ring [id] due at [at] already got its missed notice elsewhere: its saved entry must not report it again. */
        fun reportedElsewhere(c: Context, id: Long, at: Long) {
            val p = DeviceStorage.prefs(c, AlarmScheduler.PREFS)
            if (p.getLong("${AlarmScheduler.AT}$id", 0) == at) p.edit().remove("${AlarmScheduler.AT}$id").apply()
            catchUpRang(c, id, at)
        }

        /** The catch-up for [id] due at [at] started ringing: nothing left to report for it. */
        fun catchUpRang(c: Context, id: Long, at: Long) {
            val p = DeviceStorage.prefs(c, AlarmScheduler.PREFS)
            if (p.getString("$CATCH_UP$id", null)?.substringBefore(',')?.toLongOrNull() == at) p.edit().remove("$CATCH_UP$id").apply()
        }
    }
}
