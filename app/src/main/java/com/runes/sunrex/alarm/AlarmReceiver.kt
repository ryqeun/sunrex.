package com.runes.sunrex.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.runes.sunrex.R
import com.runes.sunrex.ui.RingActivity

/** Fires at alarm time (ACTION_RING), 60 s later (ACTION_BACKUP), and if the app died mid-ring (ACTION_RESUME). */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Off the main thread: a cold start after an alarm reads small files from disk. goAsync keeps the
        // broadcast (and the system's permission to start the ringing service) alive meanwhile.
        val result = goAsync()
        Thread {
            try {
                handle(context, intent)
            } catch (e: Exception) {
                EventLog.add(context, "alarm receiver error: $e")
            } finally {
                result.finish()
            }
        }.start()
    }

    internal fun handle(context: Context, intent: Intent) {
        if (intent.action == ACTION_WAKE_CHECK) return wakeCheck(context)
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, 0)
        val at = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty()
        // Fail safe: if the ring log can't be read, assume not started (worst case an extra backup ring).
        val started = try {
            RingLog.hasStarted(context, id, at)
        } catch (_: Exception) {
            false
        }
        val late = (WallClock.now() - at) / 1000
        EventLog.add(context, "${intent.action?.substringAfterLast('.')} fired #$id, ${late}s after its time (already ringing: $started)")
        // Backup (and a clock-change catch-up) only rings if the first ring never started.
        if ((intent.action == ACTION_BACKUP || intent.action == ACTION_CATCH_UP) && started) return
        val extras = { i: Intent ->
            i.putExtras(intent) // id, time, label, sound and snooze info
        }
        try {
            ContextCompat.startForegroundService(context, extras(Intent(context, RingService::class.java)))
        } catch (e: Exception) {
            // Some phones block background service starts; the ring screen can start the sound itself.
            EventLog.add(context, "service start BLOCKED: $e -> fallback notification")
            val open = PendingIntent.getActivity(
                context,
                2,
                extras(Intent(context, RingActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val nm = context.getSystemService(NotificationManager::class.java)
            // The notification itself plays the alarm sound, so it rings even if no service or screen can start.
            nm.createNotificationChannel(
                NotificationChannel(FALLBACK_CHANNEL, context.getString(R.string.channel_fallback), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(
                        android.net.Uri.parse("android.resource://${context.packageName}/${R.raw.sunrex_alarm}"),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                    )
                    vibrationPattern = RingService.VIBRATION_PATTERN
                    enableVibration(true)
                    setBypassDnd(true)
                }
            )
            nm.notify(
                FALLBACK_ID,
                NotificationCompat.Builder(context, FALLBACK_CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_alarm)
                    .setContentTitle(label.ifBlank { context.getString(R.string.wake_up) })
                    .setContentText(context.getString(R.string.fallback_text))
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setFullScreenIntent(open, true)
                    .setContentIntent(open)
                    .setOngoing(true)
                    .build()
                    .apply { flags = flags or Notification.FLAG_INSISTENT } // repeat sound until cancelled
            )
        }
    }

    private fun wakeCheck(context: Context) {
        AlarmScheduler(context).run {
            wakeCheckFired()
            scheduleWakeRing()
        }
        val open = PendingIntent.getActivity(
            context,
            4,
            Intent(context, RingActivity::class.java).putExtra(RingActivity.EXTRA_CHECK, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(WAKE_CHANNEL, context.getString(R.string.channel_wake), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(
                    android.net.Uri.parse("android.resource://${context.packageName}/${R.raw.sunrex_alarm}"),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                )
            }
        )
        nm.notify(
            WAKE_ID_NOTIFICATION,
            NotificationCompat.Builder(context, WAKE_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.still_up_title))
                .setContentText(context.getString(R.string.wake_check_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(open, true)
                .setContentIntent(open)
                .setTimeoutAfter(AlarmScheduler.WAKE_CONFIRM_MS)
                .build()
        )
        EventLog.add(context, "wake check shown")
        RingTrace.note(RingTrace.Kind.WAKE_CHECK_SHOWN, AlarmScheduler.WAKE_ID, 0)
    }

    companion object {
        const val ACTION_WAKE_CHECK = "com.runes.sunrex.WAKE_CHECK"
        const val WAKE_CHANNEL = "wake_check"
        const val WAKE_ID_NOTIFICATION = 4
        const val ACTION_RING = "com.runes.sunrex.RING"
        const val ACTION_BACKUP = "com.runes.sunrex.BACKUP"

        /** A2: the clock was moved past this alarm before it rang: ring it now, unless it already started. */
        const val ACTION_CATCH_UP = "com.runes.sunrex.CATCH_UP"

        /** The ring guard fired: the app died while ringing. Rings again whatever the ring log says. */
        const val ACTION_RESUME = "com.runes.sunrex.RESUME"
        const val FALLBACK_CHANNEL = "fallback_ring" // new id: channel sound can't change after creation
        const val FALLBACK_ID = 2
    }
}
