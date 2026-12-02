package com.runes.sunrex.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.runes.sunrex.MainActivity
import com.runes.sunrex.R

/** "You missed your 7:00 alarm" — one notification per missed alarm, with the reason. */
object MissedNotice {
    private const val CHANNEL = "missed"

    fun show(c: Context, id: Long, time: String, label: String, why: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            c, 6, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            (1000 + id).toInt(),
            NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle("You missed your $time alarm" + if (label.isNotBlank()) " ($label)" else "")
                .setContentText("Why: $why. Sunrex is furious, but not at you.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Why: $why. Sunrex is furious, but not at you. Settings has the fix."))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
