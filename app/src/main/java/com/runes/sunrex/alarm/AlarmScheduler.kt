package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.runes.sunrex.MainActivity
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import com.runes.sunrex.ui.RingActivity
import java.time.ZonedDateTime

/** Schedules each alarm with setAlarmClock(), plus a backup ring 60 s later. */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(alarm: Alarm) {
        if (!alarm.enabled) return cancel(alarm.id)
        val at = nextTrigger(alarm.hour, alarm.minute, alarm.days)
        scheduleAt(alarm.id, at, alarm.label)
    }

    fun scheduleTest(): Long {
        val at = System.currentTimeMillis() + 60_000
        scheduleAt(TEST_ID, at, "Test alarm")
        return at
    }

    fun cancel(id: Long) {
        alarmManager.cancel(pending(id, AlarmReceiver.ACTION_RING, 0, ""))
        alarmManager.cancel(pending(id, AlarmReceiver.ACTION_BACKUP, 0, ""))
    }

    suspend fun rescheduleAll() {
        AppDatabase.get(context).alarmDao().getAll().forEach { schedule(it) }
    }

    private fun scheduleAt(id: Long, at: Long, label: String) {
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at))
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(at, show),
                pending(id, AlarmReceiver.ACTION_RING, at, label),
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(at + BACKUP_DELAY_MS, show),
                pending(id, AlarmReceiver.ACTION_BACKUP, at, label),
            )
            EventLog.add(context, "scheduled #$id for $time")
        } catch (e: SecurityException) {
            // Exact-alarm permission revoked (Android 12). Settings screen shows the fix.
            Log.e("Sunrex", "Cannot schedule exact alarm", e)
            EventLog.add(context, "FAILED to schedule #$id: $e")
        }
    }

    private fun pending(id: Long, action: String, at: Long, label: String): PendingIntent {
        val ring = action == AlarmReceiver.ACTION_RING
        // Main ring opens the ring screen directly: Vivo holds broadcasts to frozen apps until they are opened.
        // The backup stays a broadcast so the two take different routes.
        val intent = Intent(context, if (ring) RingActivity::class.java else AlarmReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_TRIGGER_AT, at)
            .putExtra(EXTRA_LABEL, label)
        val code = (id * 2 + if (ring) 0 else 1).toInt()
        if (ring) return PendingIntent.getActivity(
            context, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val TEST_ID = -1L
        const val BACKUP_DELAY_MS = 60_000L
        const val EXTRA_ID = "id"
        const val EXTRA_TRIGGER_AT = "trigger_at"
        const val EXTRA_LABEL = "label"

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
