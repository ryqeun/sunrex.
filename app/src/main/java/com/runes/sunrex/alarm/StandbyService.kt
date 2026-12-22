package com.runes.sunrex.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.runes.sunrex.BuildConfig
import com.runes.sunrex.MainActivity
import com.runes.sunrex.R
import com.runes.sunrex.data.AppDatabase
import java.text.DateFormat
import java.util.Date

/**
 * Quiet "next alarm" notification kept up while any alarm is armed. A running foreground service
 * keeps Sunrex out of the "idle app" bucket that phones like Vivo freeze or force-stop.
 */
class StandbyService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val at = intent?.getLongExtra(EXTRA_NEXT, 0) ?: 0
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.channel_standby), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val time = if (at > 0) DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at)) else getString(R.string.next_alarm_soon)
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(getString(R.string.next_alarm, time))
            .setContentText(getString(R.string.standby_text))
            .setOngoing(true)
            .setContentIntent(open)
            .build()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                n,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0
            )
        } catch (e: Exception) {
            EventLog.add(this, "standby could not start: $e")
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    companion object {
        private const val CHANNEL = "standby"
        private const val NOTIFICATION_ID = 3
        private const val EXTRA_NEXT = "next"

        /** A5 (#7): false only in a build made with STANDBY_SERVICE=off (e2e A/B run); shipped builds have it on. */
        internal var enabled = BuildConfig.STANDBY_SERVICE

        /** Show the standby notification for the earliest armed alarm (or test), or stop it if none. */
        suspend fun update(c: Context) {
            if (!enabled) return // built without the standby service: nothing is started (or left running)
            if (!DeviceStorage.isUnlocked(c)) return // needs the database; back after unlock
            val now = System.currentTimeMillis()
            val all = try {
                AppDatabase.get(c).alarmDao().getAll()
            } catch (e: Exception) {
                return EventLog.add(c, "standby notice not updated: database unavailable ($e)")
            }
            val next = (
                all.filter { it.enabled }
                    // Not the ring the user chose to skip.
                    .map { AlarmScheduler.nextRing(it.hour, it.minute, it.days, it.skipAt) } +
                    AlarmScheduler.pendingTest(c).takeIf { it > now }
                )
                .filterNotNull().minOrNull()
            if (next == null) {
                c.stopService(Intent(c, StandbyService::class.java))
                return
            }
            try {
                ContextCompat.startForegroundService(c, Intent(c, StandbyService::class.java).putExtra(EXTRA_NEXT, next))
            } catch (e: Exception) {
                EventLog.add(c, "standby blocked: $e")
            }
        }
    }
}
