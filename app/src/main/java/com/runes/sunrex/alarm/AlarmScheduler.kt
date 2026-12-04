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
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(alarm: Alarm) {
        if (!alarm.enabled) return cancel(alarm.id)
        val at = nextRing(alarm.hour, alarm.minute, alarm.days, alarm.skipAt)
        scheduleAt(alarm.id, at, alarm.label, alarm.sound, Snooze(alarm.id, alarm.snoozeCount, alarm.snoozeMinutes, 0))
        // Enough to compute the next ring without the database (before first unlock).
        prefs().edit().putInt("$DAYS${alarm.id}", alarm.days).putInt("$HM${alarm.id}", alarm.hour * 60 + alarm.minute).apply()
    }

    /** Before first unlock: re-arm every future alarm from the snapshot, since the database is still locked. */
    fun rearmFromSnapshot() {
        val p = prefs()
        val now = System.currentTimeMillis()
        var n = 0
        p.all.keys.filter { it.startsWith(AT) }.forEach { key ->
            val id = key.removePrefix(AT).toLongOrNull() ?: return@forEach
            val at = p.getLong(key, 0)
            if (at <= now) return@forEach // passed while the phone was off: reported as missed after unlock
            scheduleAt(
                id,
                at,
                p.getString("$LABEL$id", "").orEmpty(),
                p.getString("$SOUND$id", null) ?: Sounds.DEFAULT.id,
                Snooze.parse(p.getString("$SNZ$id", null)),
                rememberBoot = false
            )
            n++
        }
        EventLog.add(context, "phone still locked: re-armed $n alarm(s) from snapshot")
    }

    /** Before first unlock, after alarm [id] started ringing: what the database path would do, from the snapshot. */
    fun scheduleNextLocked(id: Long) {
        val p = prefs()
        val days = p.getInt("$DAYS$id", -1)
        val hm = p.getInt("$HM$id", -1)
        when {
            days > 0 && hm >= 0 -> scheduleAt(
                id,
                nextTrigger(hm / 60, hm % 60, days),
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
        val p = prefs()
        val dao = AppDatabase.get(context).alarmDao()
        p.all.keys.filter { it.startsWith(DISABLE) }.forEach { key ->
            key.removePrefix(DISABLE).toLongOrNull()?.let { id -> dao.get(id)?.let { dao.upsert(it.copy(enabled = false)) } }
            p.edit().remove(key).apply()
            EventLog.add(context, "switched off one-time alarm ${key.removePrefix(DISABLE)} that rang before unlock")
        }
    }

    /** Snoozes use their own slot, so re-arming the alarm (e.g. opening the app) never cancels one. */
    fun scheduleSnooze(s: Snooze, label: String, sound: String): Long {
        val at = System.currentTimeMillis() + s.minutes * 60_000L
        scheduleAt(snoozeId(s.alarmId), at, label, sound, s.copy(used = s.used + 1))
        EventLog.add(context, "snoozed #${s.alarmId} for ${s.minutes} min (${s.used + 1}/${s.max})")
        return at
    }

    fun scheduleTest(): Long {
        val at = System.currentTimeMillis() + 60_000
        scheduleAt(TEST_ID, at, context.getString(R.string.label_test))
        prefs().edit().putLong(TEST_AT, at).apply()
        return at
    }

    /** A few minutes after a mission, check the user is still up. */
    fun scheduleWakeCheck() {
        val at = System.currentTimeMillis() + WAKE_CHECK_DELAY_MS
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent()), wakeCheckIntent())
            EventLog.add(context, "wake check scheduled in ${WAKE_CHECK_DELAY_MS / 60_000} min")
        } catch (e: SecurityException) {
            EventLog.add(context, "FAILED to schedule wake check: $e")
        }
    }

    /** Ring again (with the mission) unless the user confirms the wake check in time. */
    fun scheduleWakeRing() = scheduleAt(WAKE_ID, System.currentTimeMillis() + WAKE_CONFIRM_MS, context.getString(R.string.label_wake_ring))

    fun confirmAwake() {
        cancelWakeCheck()
        EventLog.add(context, "user confirmed awake")
    }

    /** Drop any pending wake check and its re-ring. */
    fun cancelWakeCheck() {
        alarmManager.cancel(wakeCheckIntent())
        cancel(WAKE_ID)
    }

    private fun wakeCheckIntent() = PendingIntent.getBroadcast(
        context,
        WAKE_CHECK_CODE,
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_WAKE_CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun showIntent() = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun cancel(id: Long) {
        alarmManager.cancel(pending(id, AlarmReceiver.ACTION_RING, 0, "")!!)
        alarmManager.cancel(pending(id, AlarmReceiver.ACTION_BACKUP, 0, "")!!)
        prefs().edit().apply { listOf(AT, LABEL, SOUND, SNZ, DAYS, HM).forEach { remove("$it$id") } }.apply()
    }

    /** Any alarm we set that came due and never rang gets one "you missed it" notification. */
    private fun reportMissed(cause: String?) {
        val p = prefs()
        val now = System.currentTimeMillis()
        val rebooted = bootCount() != p.getInt(BOOT_COUNT, -1)
        p.all.keys.filter { it.startsWith(AT) }.forEach { key ->
            val id = key.removePrefix(AT).toLongOrNull() ?: return@forEach
            val at = p.getLong(key, 0)
            if (now < at + BACKUP_DELAY_MS + 60_000 || RingLog.hasStarted(context, id, at)) return@forEach
            val why = when {
                rebooted -> context.getString(R.string.why_rebooted)
                cause == "TIME_SET" || cause == "TIMEZONE_CHANGED" -> context.getString(R.string.why_clock)
                alarmsErasedFlag -> context.getString(R.string.why_killed)
                else -> context.getString(R.string.why_unknown)
            }
            val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
            EventLog.add(context, "MISSED #$id at $time: $why")
            RingStats.missed(context, id, at)
            MissedNotice.show(context, id, time, p.getString("$LABEL$id", "").orEmpty(), why)
            p.edit().remove(key).apply()
        }
    }
    private var alarmsErasedFlag = false

    /** [detectKill] is false after an app update, which may drop alarms legitimately. */
    suspend fun rescheduleAll(detectKill: Boolean = true, cause: String? = null) = RESCHEDULE.withLock { rescheduleLocked(detectKill, cause) }

    // CORE-33: app start and a broadcast can re-arm at the same moment (e2e API 37: same ms after a force-stop).
    // Run one at a time, so a missed alarm is reported and counted once and a force-close is flagged once.
    private suspend fun rescheduleLocked(detectKill: Boolean, cause: String?) {
        UnsolvedRing.resume(context, cause ?: "app start") // H2: a ring cut off by a reboot or force-stop
        if (!DeviceStorage.isUnlocked(context)) return rearmFromSnapshot()
        applyPendingDisables()
        // Alarms gone without a reboot since we set them = the phone force-stopped Sunrex,
        // unless Android stopped our private space / profile (CORE-27: no force-closed banner then).
        val erased = detectKill && alarmsErased() && bootCount() == prefs().getInt(BOOT_COUNT, -1)
        val spaceLocked = erased && SpaceLock.detect(context, prefs().getLong(ARMED_AT, 0))
        alarmsErasedFlag = erased && !spaceLocked
        if (spaceLocked) EventLog.add(context, "exit: space locked")
        reportMissed(cause)
        if (alarmsErasedFlag) {
            EventLog.add(context, "alarms were ERASED without a reboot: the phone force-stopped Sunrex")
            prefs().edit().putBoolean(KILLED, true).apply()
        }
        pendingTest(context).takeIf { it > System.currentTimeMillis() }?.let { scheduleAt(TEST_ID, it, context.getString(R.string.label_test)) }
        AppDatabase.get(context).alarmDao().getAll().forEach { schedule(it) }
        StandbyService.update(context)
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
            PermissionState.logIfChanged(context, "arming #$id")
        } catch (_: Exception) {}
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(at, show),
                pending(id, AlarmReceiver.ACTION_RING, at, label, sound = sound, snooze = snooze)!!
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(at + BACKUP_DELAY_MS, show),
                pending(id, AlarmReceiver.ACTION_BACKUP, at, label, sound = sound, snooze = snooze)!!
            )
            EventLog.add(context, "scheduled #$id for $time")
            prefs().edit().putLong("$AT$id", at).putString("$LABEL$id", label).putString("$SOUND$id", sound)
                .putString("$SNZ$id", snooze.encode()).apply()
            if (rememberBoot) prefs().edit().putInt(BOOT_COUNT, bootCount()).putLong(ARMED_AT, System.currentTimeMillis()).apply()
        } catch (e: SecurityException) {
            // Exact-alarm permission revoked (Android 12). Settings screen shows the fix.
            Log.e("Sunrex", "Cannot schedule exact alarm", e)
            EventLog.add(context, "FAILED to schedule #$id: $e")
        }
    }

    private fun prefs() = DeviceStorage.prefs(context, PREFS) // readable before first unlock
    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    fun wasKilled() = prefs().getBoolean(KILLED, false)
    fun clearKilled() = prefs().edit().putBoolean(KILLED, false).apply()

    /** Force-stop deletes all of an app's alarms; a missing alarm proves it happened. */
    private suspend fun alarmsErased(): Boolean {
        val ids = AppDatabase.get(context).alarmDao().getAll().filter { it.enabled }.map { it.id } +
            listOfNotNull(TEST_ID.takeIf { pendingTest(context) > System.currentTimeMillis() })
        return ids.any { pending(it, AlarmReceiver.ACTION_RING, 0, "", PendingIntent.FLAG_NO_CREATE) == null } ||
            alarmClockGone()
    }

    /**
     * CORE-33 (e2e `escape`, API 26): Android 8 drops a force-stopped app's alarms but keeps its PendingIntents, so
     * the check above says "armed". Also ask Android what alarm clock it will ring next: if our earliest future
     * alarm is earlier than that (or there is none), ours is gone. Another app's earlier alarm hides nothing of ours.
     */
    private fun alarmClockGone(): Boolean {
        val now = System.currentTimeMillis()
        val ours = prefs().all.filterKeys { it.startsWith(AT) }.values.mapNotNull { it as? Long }
            .filter { it > now + CLOCK_SLACK_MS }.minOrNull() ?: return false
        val next = alarmManager.nextAlarmClock ?: return true
        return next.triggerTime > ours
    }

    private fun pending(
        id: Long,
        action: String,
        at: Long,
        label: String,
        extraFlags: Int = 0,
        sound: String = "",
        snooze: Snooze = Snooze.NONE
    ): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_TRIGGER_AT, at)
            .putExtra(EXTRA_LABEL, label)
            .putExtra(EXTRA_SOUND, sound)
            .also { snooze.putInto(it) }
        val code = (id * 2 + if (action == AlarmReceiver.ACTION_BACKUP) 1 else 0).toInt()
        return PendingIntent.getBroadcast(
            context,
            code,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT or extraFlags
        )
    }

    companion object {
        private val RESCHEDULE = Mutex()
        const val TEST_ID = -1L
        private const val SNOOZE_ID_BASE = -1_000_000L // far below the real (positive) and special (-1, -2) ids
        fun snoozeId(alarmId: Long) = SNOOZE_ID_BASE - alarmId

        /** Next ring time, passing over the one ring the user chose to skip (repeating alarms only). */
        fun nextRing(hour: Int, minute: Int, days: Int, skipAt: Long, now: ZonedDateTime = ZonedDateTime.now()): Long {
            val t = nextTrigger(hour, minute, days, now)
            if (days == 0 || t != skipAt) return t
            return nextTrigger(hour, minute, days, java.time.Instant.ofEpochMilli(t).atZone(now.zone))
        }
        const val WAKE_ID = -2L // the re-ring after a missed wake check
        private const val WAKE_CHECK_CODE = -1000
        const val WAKE_CHECK_DELAY_MS = 3 * 60_000L
        const val WAKE_CONFIRM_MS = 60_000L
        private const val PREFS = "scheduler"
        private const val TEST_AT = "test_at"
        private const val BOOT_COUNT = "boot_count"
        private const val ARMED_AT = "armed_at" // CORE-27: exit reasons after this belong to the armed alarms
        private const val AT = "at_"
        private const val CLOCK_SLACK_MS = 5_000L // an alarm this close may be firing right now
        private const val LABEL = "label_"
        private const val SOUND = "sound_"
        private const val SNZ = "snz_"
        private const val DAYS = "days_"
        private const val HM = "hm_"
        private const val DISABLE = "disable_"
        private const val KILLED = "killed"

        fun pendingTest(c: Context) = DeviceStorage.prefs(c, PREFS).getLong(TEST_AT, 0)
        const val BACKUP_DELAY_MS = 60_000L
        const val EXTRA_ID = "id"
        const val EXTRA_TRIGGER_AT = "trigger_at"
        const val EXTRA_LABEL = "label"
        const val EXTRA_SOUND = "sound"

        /** Next time strictly after [now] that matches hour:minute and the day mask (0 = any day). */
        fun nextTrigger(hour: Int, minute: Int, days: Int, now: ZonedDateTime = ZonedDateTime.now()): Long {
            for (offset in 0..7L) {
                val date = now.toLocalDate().plusDays(offset)
                val candidate = date.atTime(hour, minute).atZone(now.zone)
                val dayBit = 1 shl (date.dayOfWeek.value - 1)
                if (candidate.isAfter(now) && (days == 0 || days and dayBit != 0)) {
                    return candidate.toInstant().toEpochMilli()
                }
            }
            error("No trigger found")
        }
    }
}
