package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import com.runes.sunrex.MainActivity
import com.runes.sunrex.R
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.ZonedDateTime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Schedules each alarm with setAlarmClock(), plus a backup ring 60 s later. */
@Suppress("TooManyFunctions") // one per kind of ring; splitting it would spread the alarm slots over files
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(alarm: Alarm) {
        if (!alarm.enabled) return cancel(alarm.id)
        MissedCheck.keepDueTime(context, alarm.id) // L1: its armed time came due but hasn't rung yet: not replaced
        MissionPick.save(context, alarm)
        val at = nextRing(alarm)
        scheduleAt(alarm.id, at, alarm.label, alarm.sound, Snooze(alarm.id, alarm.snoozeCount, alarm.snoozeMinutes, 0))
        // Enough to compute the next ring without the database (before first unlock).
        prefs.edit().putInt("$DAYS${alarm.id}", alarm.days).putInt("$HM${alarm.id}", alarm.hour * 60 + alarm.minute).apply()
    }

    /** Before first unlock: re-arm every future alarm from the snapshot, since the database is still locked. */
    fun rearmFromSnapshot() {
        val n = rearmSaved(rememberBoot = false)
        rearmWakeCheck(rememberBoot = false)
        EventLog.add(context, "phone still locked: re-armed $n alarm(s) from snapshot")
    }

    /**
     * Every saved future ring (alarms, snoozes, the "Still up?" re-ring, the test alarm), armed again from prefs.
     * Android erases them all on a force-stop; only database alarms could come back from the database.
     */
    private fun rearmSaved(rememberBoot: Boolean): Int {
        val p = prefs
        val now = WallClock.now()
        var n = 0
        p.all.keys.filter { it.startsWith(AT) }.forEach { key ->
            val id = key.removePrefix(AT).toLongOrNull() ?: return@forEach
            if (rememberBoot && id == TEST_ID) return@forEach // unlocked: re-armed from TEST_AT, as before
            val at = (p.all[key] as? Long) ?: return@forEach EventLog.add(context, "snapshot entry $id unreadable: skipped")
            if (at <= now) return@forEach // passed while the phone was off: reported as missed after unlock
            scheduleAt(
                id,
                at,
                p.getString("$LABEL$id", "").orEmpty(),
                p.getString("$SOUND$id", null) ?: Sounds.DEFAULT.id,
                Snooze.parse(p.getString("$SNZ$id", null)),
                rememberBoot = rememberBoot
            )
            n++
        }
        return n
    }

    /** A saved "Still up?" check comes back after a restart; one that came due meanwhile (within 3 h) is shown now. */
    private fun rearmWakeCheck(rememberBoot: Boolean) {
        if (prefs.contains(WAKE_CHECK_AT) && prefs.all[WAKE_CHECK_AT] !is Long) {
            prefs.edit().remove(WAKE_CHECK_AT).apply()
            return EventLog.add(context, "wake check time unreadable: dropped")
        }
        val at = prefs.getLong(WAKE_CHECK_AT, 0).takeIf { it > 0 } ?: return
        val now = WallClock.now()
        if (now - at >= LongRing.MAX_AFTER_ALARM_MS) {
            prefs.edit().remove(WAKE_CHECK_AT).apply()
            return EventLog.add(context, "wake check not re-armed: ${(now - at) / 60_000} min after its time")
        }
        scheduleWakeCheck(maxOf(at, now + CATCH_UP_IN_MS), rearm = true, rememberBoot = rememberBoot)
    }

    /**
     * L1: the database failed while re-arming. A repeating alarm whose saved ring has passed gets its next ring from
     * the snapshot (days + time), so it isn't lost until the database is back. One-time alarms have nothing next.
     */
    private fun rearmNextFromSnapshot() {
        val p = prefs
        val now = WallClock.now()
        p.all.keys.filter { it.startsWith(DAYS) }.mapNotNull { it.removePrefix(DAYS).toLongOrNull() }.filter { it > 0 }.forEach { id ->
            val days = p.getInt("$DAYS$id", 0)
            val hm = p.getInt("$HM$id", -1)
            if (days == 0 || hm < 0 || p.getLong("$AT$id", 0) > now) return@forEach
            scheduleAt(
                id,
                nextTrigger(hm / 60, hm % 60, days),
                p.getString("$LABEL$id", "").orEmpty(),
                p.getString("$SOUND$id", null) ?: Sounds.DEFAULT.id,
                Snooze.parse(p.getString("$SNZ$id", null)).copy(used = 0)
            )
        }
    }

    /** Before first unlock, after alarm [id] started ringing: what the database path would do, from the snapshot. */
    fun scheduleNextLocked(id: Long) {
        val p = prefs
        val days = p.getInt("$DAYS$id", -1)
        val hm = p.getInt("$HM$id", -1)
        MissedCheck.keepDueTime(context, id)
        // A ring that ended late (a queued catch-up, or a re-delivered ring reported missed) can finish after this
        // alarm's next time was already armed, e.g. kept at its absolute time across a zone change. That armed time
        // still stands: moving it from the snapshot would drop a ring that has not come due yet.
        val armed = p.getLong("$AT$id", 0).takeIf { it > WallClock.now() }
        when {
            days > 0 && hm >= 0 -> scheduleAt(
                id,
                armed ?: nextTrigger(hm / 60, hm % 60, days),
                p.getString("$LABEL$id", "").orEmpty(),
                p.getString("$SOUND$id", null) ?: Sounds.DEFAULT.id,
                Snooze.parse(p.getString("$SNZ$id", null)).copy(used = 0)
            )

            days == 0 -> { // one-time: switch it off in the database once the phone is unlocked
                p.edit().putBoolean("$DISABLE$id", true).apply()
                cancel(id)
            }
        }
    }

    /** One-time alarms that rang before first unlock get switched off now. */
    private suspend fun applyPendingDisables() {
        val p = prefs
        val dao = AppDatabase.get(context).alarmDao()
        p.all.keys.filter { it.startsWith(DISABLE) }.forEach { key ->
            key.removePrefix(DISABLE).toLongOrNull()?.let { id -> dao.get(id)?.let { dao.upsert(it.copy(enabled = false)) } }
            p.edit().remove(key).apply()
            EventLog.add(context, "switched off one-time alarm ${key.removePrefix(DISABLE)} that rang before unlock")
        }
    }

    /** Snoozes use their own slot, so re-arming the alarm (e.g. opening the app) never cancels one. */
    fun scheduleSnooze(s: Snooze, label: String, sound: String): Long {
        val at = WallClock.now() + s.minutes * 60_000L
        // L1: the slot may still hold an earlier snooze that came due and never rang (force-stopped, then rebooted
        // and still locked, where no missed check runs): it is reported (or rung) before its time is overwritten.
        MissedCheck.settleSlot(context, snoozeId(s.alarmId), rebooted = bootCount != prefs.getInt(BOOT_COUNT, -1))
        scheduleAt(snoozeId(s.alarmId), at, label, sound, s.copy(used = s.used + 1))
        EventLog.add(context, "snoozed #${s.alarmId} for ${s.minutes} min (${s.used + 1}/${s.max})")
        return at
    }

    fun scheduleTest(inMs: Long = 60_000): Long {
        val at = WallClock.now() + inMs
        scheduleAt(TEST_ID, at, context.getString(R.string.label_test))
        prefs.edit().putLong(TEST_AT, at).apply()
        return at
    }

    fun cancelTest() {
        cancel(TEST_ID)
        prefs.edit().remove(TEST_AT).apply()
    }

    /**
     * A few minutes after a mission, check the user is still up. Saved like the other rings (A1), so a restart or
     * reboot before it fires arms it again ([rearm]: that re-arm).
     */
    fun scheduleWakeCheck(at: Long = WallClock.now() + WAKE_CHECK_DELAY_MS, rearm: Boolean = false, rememberBoot: Boolean = true) {
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(context)), wakeCheckIntent(context))
            prefs.edit().putLong(WAKE_CHECK_AT, at).apply()
            if (rememberBoot) rememberArmed()
            EventLog.add(context, if (rearm) "wake check re-armed" else "wake check scheduled in ${WAKE_CHECK_DELAY_MS / 60_000} min")
        } catch (e: SecurityException) {
            EventLog.add(context, "FAILED to schedule wake check: $e")
        }
    }

    /** The wake check fired: its re-ring (WAKE_ID) is saved from here on. */
    fun wakeCheckFired() = prefs.edit().remove(WAKE_CHECK_AT).apply()

    /** Ring again (with the mission) unless the user confirms the wake check in time. */
    fun scheduleWakeRing() = scheduleAt(WAKE_ID, WallClock.now() + WAKE_CONFIRM_MS, context.getString(R.string.label_wake_ring))

    fun confirmAwake() {
        cancelWakeCheck()
        EventLog.add(context, "user confirmed awake")
    }

    /**
     * A ring starts: it takes the place of a waiting "Still up?". A test alarm only borrows that place: the check that
     * was waiting for a real alarm is owed until the test is over ([takeOwedCheck]).
     */
    fun ringReplacesWakeCheck(id: Long) {
        val waiting = prefs.contains(WAKE_CHECK_AT) || (prefs.all["$AT$WAKE_ID"] as? Long ?: 0) > WallClock.now()
        if (id != TEST_ID) {
            prefs.edit().remove(OWED_CHECK).apply()
        } else if (waiting) {
            oweCheck()
        }
        cancelWakeCheck()
    }

    fun oweCheck() = prefs.edit().putBoolean(OWED_CHECK, true).apply()

    fun takeOwedCheck(): Boolean = prefs.contains(OWED_CHECK).also { if (it) prefs.edit().remove(OWED_CHECK).apply() }

    /** Drop any pending wake check and its re-ring. */
    fun cancelWakeCheck() {
        alarmManager.cancel(wakeCheckIntent(context))
        wakeCheckFired()
        cancel(WAKE_ID)
    }

    fun cancel(id: Long) {
        alarmManager.cancel(pending(context, id, AlarmReceiver.ACTION_RING, 0, "")!!)
        alarmManager.cancel(pending(context, id, AlarmReceiver.ACTION_BACKUP, 0, "")!!)
        alarmManager.cancel(pending(context, id, AlarmReceiver.ACTION_CATCH_UP, 0, "")!!)
        prefs.edit().apply { listOf(AT, LABEL, SOUND, SNZ, DAYS, HM).forEach { remove("$it$id") } }.apply()
    }

    /** [detectKill] is false after an app update, which may drop alarms legitimately. */
    suspend fun rescheduleAll(detectKill: Boolean = true, cause: String? = null) = RESCHEDULE.withLock { rescheduleLocked(detectKill, cause) }

    // CORE-33: app start and a broadcast can re-arm at the same moment (e2e API 37: same ms after a force-stop).
    // Run one at a time, so a missed alarm is reported and counted once and a force-close is flagged once.
    private suspend fun rescheduleLocked(detectKill: Boolean, cause: String?) {
        UnsolvedRing.resume(context, cause ?: "app start") // H2: a ring cut off by a reboot or force-stop
        if (!DeviceStorage.isUnlocked(context)) return rearmFromSnapshot()
        val db = loadAlarms()
        // Alarms gone without a reboot since we set them = the phone force-stopped Sunrex,
        // unless Android stopped our private space / profile (CORE-27: no force-closed banner then).
        val erased = detectKill && alarmsErased(db) && bootCount == prefs.getInt(BOOT_COUNT, -1)
        val spaceLocked = erased && SpaceLock.detect(context, prefs.getLong(ARMED_AT, 0))
        val alarmsErasedFlag = erased && !spaceLocked
        if (spaceLocked) EventLog.add(context, "exit: space locked")
        MissedCheck(context, rebooted = bootCount != prefs.getInt(BOOT_COUNT, -1), erased = alarmsErasedFlag).run(cause)
        if (alarmsErasedFlag) {
            EventLog.add(context, "alarms were ERASED without a reboot: the phone force-stopped Sunrex")
            prefs.edit().putBoolean(KILLED, true).putLong(KILLED_AT, WallClock.now()).apply()
        }
        // A1: every saved ring first (snoozes, "Still up?", test alarm), then the database's own alarms on top.
        rearmSaved(rememberBoot = true)
        rearmWakeCheck(rememberBoot = true)
        pendingTest(context).takeIf { it > WallClock.now() }?.let { scheduleAt(TEST_ID, it, context.getString(R.string.label_test)) }
        val alarms = db ?: return rearmNextFromSnapshot()
        val known = alarms.map { it.id }.toSet()
        prefs.all.keys.filter { it.startsWith(AT) }.mapNotNull { it.removePrefix(AT).toLongOrNull() }
            .filter { it > 0 && it !in known }.forEach { cancel(it) } // a deleted alarm's leftover entry
        alarms.forEach { schedule(it) }
        StandbyService.update(context)
    }

    /** L1: a full disk or broken database must not stop the re-arm: the saved rings don't need it (null then). */
    private suspend fun loadAlarms(): List<Alarm>? = try {
        applyPendingDisables()
        AppDatabase.get(context).alarmDao().getAll()
    } catch (e: Exception) {
        EventLog.add(context, "database unavailable while re-arming ($e): re-arming saved rings only")
        null
    }

    private fun scheduleAt(id: Long, at: Long, label: String, sound: String = Sounds.DEFAULT.id, snooze: Snooze = Snooze.NONE, rememberBoot: Boolean = true) {
        val show = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at))
        // PERMS-3: read (never act on) what the phone allows before arming; logged only when it changed.
        try {
            val s = PermissionState.logIfChanged(context, "arming #$id")
            // L6: armed while Do Not Disturb mutes alarms: logged each time (the banner and Settings say how to fix it)
            if (s[PermissionState.Item.DND] == PermissionState.Status.MISSING) {
                EventLog.add(context, "WARNING: #$id armed while Do Not Disturb blocks alarms: it will ring silently")
            }
        } catch (_: Exception) {}
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(at, show),
                pending(context, id, AlarmReceiver.ACTION_RING, at, label, sound = sound, snooze = snooze)!!
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(at + BACKUP_DELAY_MS, show),
                pending(context, id, AlarmReceiver.ACTION_BACKUP, at, label, sound = sound, snooze = snooze)!!
            )
            EventLog.add(context, "scheduled #$id for $time")
            prefs.edit().putLong("$AT$id", at).putString("$LABEL$id", label).putString("$SOUND$id", sound)
                .putString("$SNZ$id", snooze.encode()).apply()
            if (rememberBoot) rememberArmed()
        } catch (e: SecurityException) {
            // Exact-alarm permission revoked (Android 12). Settings screen shows the fix.
            Log.e("Sunrex", "Cannot schedule exact alarm", e)
            EventLog.add(context, "FAILED to schedule #$id: $e")
        }
    }

    /** Which boot (and when, on both clocks) our alarms were last armed: force-stop, reboot and clock-jump checks. */
    private fun rememberArmed() = prefs.edit().putInt(BOOT_COUNT, bootCount).putLong(ARMED_AT, WallClock.now())
        .putLong(ARMED_ELAPSED, android.os.SystemClock.elapsedRealtime()).apply()

    private val prefs get() = DeviceStorage.prefs(context, PREFS) // readable before first unlock
    private val bootCount get() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    fun wasKilled() = prefs.getBoolean(KILLED, false)

    /** When a force-stop was last detected (0 = never): A3 asks for the recent-apps lock again after it. */
    val killedAt get() = prefs.getLong(KILLED_AT, 0)
    fun clearKilled() = prefs.edit().putBoolean(KILLED, false).apply()

    /** Force-stop deletes all of an app's alarms; a missing alarm proves it happened. */
    private fun alarmsErased(db: List<Alarm>?): Boolean {
        val ids = db.orEmpty().filter { it.enabled }.map { it.id } +
            listOfNotNull(TEST_ID.takeIf { pendingTest(context) > WallClock.now() })
        return ids.any { pending(context, it, AlarmReceiver.ACTION_RING, 0, "", PendingIntent.FLAG_NO_CREATE) == null } ||
            alarmClockGone()
    }

    /**
     * CORE-33 (e2e `escape`, API 26): Android 8 drops a force-stopped app's alarms but keeps its PendingIntents, so
     * the check above says "armed". Also ask Android what alarm clock it will ring next: if our earliest future
     * alarm is earlier than that (or there is none), ours is gone. Another app's earlier alarm hides nothing of ours.
     */
    private fun alarmClockGone(): Boolean {
        val now = WallClock.now()
        val ours = prefs.all.filterKeys { it.startsWith(AT) || it == WAKE_CHECK_AT }.values.mapNotNull { it as? Long }
            .filter { it > now + CLOCK_SLACK_MS }.minOrNull() ?: return false
        val next = alarmManager.nextAlarmClock ?: return true
        return next.triggerTime > ours
    }

    companion object {
        private val RESCHEDULE = Mutex()

        internal fun pending(
            context: Context,
            id: Long,
            action: String,
            at: Long,
            label: String,
            extraFlags: Int = 0,
            sound: String = "",
            snooze: Snooze = Snooze.NONE,
            countFrom: Long = 0
        ): PendingIntent? {
            val intent = Intent(context, AlarmReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_TRIGGER_AT, at)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_SOUND, sound)
                .also { snooze.putInto(it) }
                .also { if (countFrom > 0) it.putExtra(EXTRA_COUNT_FROM, countFrom) }
            // ACTION_CATCH_UP shares ACTION_RING's code: a different action keeps it a separate PendingIntent.
            val code = (id * 2 + if (action == AlarmReceiver.ACTION_BACKUP) 1 else 0).toInt()
            return PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT or extraFlags
            )
        }

        private fun wakeCheckIntent(c: Context) = PendingIntent.getBroadcast(
            c,
            WAKE_CHECK_CODE,
            Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_WAKE_CHECK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        internal fun showIntent(c: Context) = PendingIntent.getActivity(
            c,
            0,
            Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        /** Why an alarm that came due never rang, for the missed notice. */
        internal fun missedWhy(c: Context, rebooted: Boolean, cause: String?, erased: Boolean) = c.getString(
            when {
                rebooted -> R.string.why_rebooted
                cause == "TIME_SET" || cause == "TIMEZONE_CHANGED" -> R.string.why_clock
                erased -> R.string.why_killed
                else -> R.string.why_unknown
            }
        )
        const val TEST_ID = -1L
        private const val SNOOZE_ID_BASE = -1_000_000L // far below the real (positive) and special (-1, -2) ids
        fun snoozeId(alarmId: Long) = SNOOZE_ID_BASE - alarmId

        /** Next ring time, passing over the one ring the user chose to skip (repeating alarms only). */
        fun nextRing(hour: Int, minute: Int, days: Int, skipAt: Long, now: ZonedDateTime = WallClock.zoned()): Long {
            val t = nextTrigger(hour, minute, days, now)
            if (days == 0 || t != skipAt) return t
            return nextTrigger(hour, minute, days, java.time.Instant.ofEpochMilli(t).atZone(now.zone))
        }

        /**
         * When [a] rings next. A holiday counts for repeating alarms only, and never longer than [Holiday.MAX_DAYS]: a
         * damaged value or a clock set back years must not keep an alarm quiet for good.
         */
        fun nextRing(a: Alarm, now: ZonedDateTime = WallClock.zoned()): Long {
            val from = if (a.repeats && Holiday.isOn(a.pauseUntil, now.toInstant().toEpochMilli())) {
                java.time.Instant.ofEpochMilli(a.pauseUntil - 1).atZone(now.zone) // an alarm at the very end still rings
            } else {
                now
            }
            return nextRing(a.hour, a.minute, a.days, a.skipAt, from)
        }
        const val WAKE_ID = -2L // the re-ring after a missed wake check
        private const val WAKE_CHECK_CODE = -1000
        const val WAKE_CHECK_DELAY_MS = 3 * 60_000L
        const val WAKE_CONFIRM_MS = 60_000L
        internal const val PREFS = "scheduler"
        private const val TEST_AT = "test_at"
        internal const val BOOT_COUNT = "boot_count"
        internal const val ARMED_AT = "armed_at" // CORE-27: exit reasons after this belong to the armed alarms
        internal const val CATCH_UP_IN_MS = 1_500L
        internal const val ARMED_ELAPSED = "armed_elapsed" // A2: the monotonic clock at ARMED_AT (same boot)
        private const val WAKE_CHECK_AT = "wake_check_at"
        private const val OWED_CHECK = "owed_check"
        internal const val AT = "at_"
        private const val CLOCK_SLACK_MS = 5_000L // an alarm this close may be firing right now
        internal const val LABEL = "label_"
        internal const val SOUND = "sound_"
        internal const val SNZ = "snz_"
        private const val DAYS = "days_"
        private const val HM = "hm_"
        private const val DISABLE = "disable_"
        private const val KILLED = "killed"
        private const val KILLED_AT = "killed_at"

        /** When the next snoozed ring comes back, or 0. For the home screen only. */
        fun pendingSnooze(c: Context, now: Long = WallClock.now()): Long = DeviceStorage.prefs(c, PREFS).all
            .filterKeys { k -> k.startsWith(AT) && (k.removePrefix(AT).toLongOrNull() ?: 0) < SNOOZE_ID_BASE }
            .values.filterIsInstance<Long>().filter { it > now }.minOrNull() ?: 0

        /** When an unanswered "Still up?" rings again; 0 when none is waiting. */
        fun wakeRingAt(c: Context) = DeviceStorage.prefs(c, PREFS).getLong("$AT$WAKE_ID", 0)
        fun pendingTest(c: Context) = DeviceStorage.prefs(c, PREFS).getLong(TEST_AT, 0)
        const val BACKUP_DELAY_MS = 60_000L
        const val EXTRA_ID = "id"
        const val EXTRA_TRIGGER_AT = "trigger_at"
        const val EXTRA_LABEL = "label"
        const val EXTRA_SOUND = "sound"

        /** L1: where the 3 h ring limit counts from, when not the alarm time (a catch-up after the clock jumped). */
        const val EXTRA_COUNT_FROM = "count_from"

        /** Next time strictly after [now] that matches hour:minute and the day mask (0 = any day). */
        fun nextTrigger(hour: Int, minute: Int, days: Int, now: ZonedDateTime = WallClock.zoned()): Long {
            val repeat = days and ALL_DAYS // only Monday to Sunday
            for (offset in 0..7L) {
                val date = now.toLocalDate().plusDays(offset)
                val candidate = date.atTime(safeTime(hour, minute)).atZone(now.zone)
                val dayBit = 1 shl (date.dayOfWeek.value - 1)
                if (candidate.isAfter(now) && (repeat == 0 || repeat and dayBit != 0)) {
                    return candidate.toInstant().toEpochMilli()
                }
            }
            error("No trigger found")
        }
    }
}
