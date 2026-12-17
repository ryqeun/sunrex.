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
    internal fun handled(id: Long, at: Long) = RingLog.hasStarted(context, id, at) || UnsolvedRing.isWaiting(context, id, at) || RingLog.isDone(context, id, at)

    /** [countFrom]: where the 3 h ring limit counts from (the moved clock's now: by real time it is on time). */
    internal fun catchUp(id: Long, at: Long, cause: String, countFrom: Long = at) {
        try {
            armCatchUp(id, at, countFrom)
            // L1: saved, so a force-stop or reboot before it rings still ends in a ring or a missed notice.
            // L1: one catch-up per alarm: a second clock jump past the same alarm (now due at its next time) joins
            // the one still waiting, so the ring that comes covers both times and neither is lost.
            val waiting = parse(prefs.getString("$CATCH_UP$id", null)).first.filter { it != at && !handled(id, it) }
            prefs.edit().putString("$CATCH_UP$id", encode(waiting + at, now)).apply()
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
            val (ats, armedAt) = parse(prefs.getString(key, null))
            val owed = if (id == null) emptyList() else ats.filter { !handled(id, it) }
            when {
                id == null || owed.isEmpty() -> prefs.edit().remove(key).apply()

                now in armedAt until armedAt + LATE_MS -> Unit

                // on its way

                else -> {
                    owed.forEach { report(id, it, cause, " (catch-up never rang)") }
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
            catchUpReported(c, id, at)
        }

        /**
         * L1: [id]'s armed time is about to be replaced by its next time (a ring of it started late, e.g. after
         * waiting in line). If that armed time already came due and never rang, it rings first, on its own slot.
         */
        fun keepDueTime(c: Context, id: Long) {
            val p = DeviceStorage.prefs(c, AlarmScheduler.PREFS)
            val at = p.getLong("${AlarmScheduler.AT}$id", 0)
            val now = WallClock.now()
            if (at <= 0 || at > now || at in parse(p.getString("$CATCH_UP$id", null)).first) return
            val check = MissedCheck(c, rebooted = false, erased = false)
            if (!check.handled(id, at)) check.catchUp(id, at, "next time armed before it rang", countFrom = now)
        }

        /**
         * L1: [id]'s saved time is about to be overwritten (a new snooze on the same slot). If that time came due and
         * never rang, it rings now when only just due, or gets its missed notice, so it is never silently gone.
         */
        fun settleSlot(c: Context, id: Long, rebooted: Boolean) {
            val p = DeviceStorage.prefs(c, AlarmScheduler.PREFS)
            val at = p.getLong("${AlarmScheduler.AT}$id", 0)
            val now = WallClock.now()
            if (at <= 0 || at > now || at in parse(p.getString("$CATCH_UP$id", null)).first) return
            val check = MissedCheck(c, rebooted = rebooted, erased = false)
            when {
                check.handled(id, at) -> Unit
                now < at + LATE_MS -> check.catchUp(id, at, "snoozed again before it rang", countFrom = now)
                else -> check.report(id, at, null, " (snoozed again before it rang)")
            }
        }

        /** Saved as "at;at…,armedAt" (one time before L1's merge: "at,armedAt", read the same way). */
        private fun parse(v: String?): Pair<List<Long>, Long> {
            val parts = v.orEmpty().split(',')
            return parts[0].split(';').mapNotNull { it.toLongOrNull() } to (parts.getOrNull(1)?.toLongOrNull() ?: 0L)
        }

        private fun encode(ats: List<Long>, armedAt: Long) = ats.joinToString(";") + ",$armedAt"

        /**
         * The catch-up for [id] due at [at] started ringing: nothing left to report for it. Any earlier time of the
         * same alarm that joined it (the clock jumped past it twice) rings in this same ring: noted as rung and done.
         */
        fun catchUpRang(c: Context, id: Long, at: Long) {
            val p = DeviceStorage.prefs(c, AlarmScheduler.PREFS)
            val (ats, _) = parse(p.getString("$CATCH_UP$id", null))
            if (at !in ats) return
            (ats - at).forEach {
                RingTrace.note(RingTrace.Kind.RANG, id, it)
                RingLog.markDone(c, id, it)
                EventLog.add(c, "ring #$id also covers its time ${DateFormat.getDateTimeInstance().format(Date(it))} (the clock was moved past both)")
            }
            p.edit().remove("$CATCH_UP$id").apply()
        }

        /** [id] due at [at] got its missed notice elsewhere: only that time leaves the catch-up list. */
        private fun catchUpReported(c: Context, id: Long, at: Long) {
            val p = DeviceStorage.prefs(c, AlarmScheduler.PREFS)
            val (ats, armedAt) = parse(p.getString("$CATCH_UP$id", null))
            if (at !in ats) return
            val left = ats - at
            p.edit().apply { if (left.isEmpty()) remove("$CATCH_UP$id") else putString("$CATCH_UP$id", encode(left, armedAt)) }.apply()
        }
    }
}
