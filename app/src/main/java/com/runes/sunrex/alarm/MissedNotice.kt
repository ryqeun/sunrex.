package com.runes.sunrex.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import com.runes.sunrex.MainActivity
import com.runes.sunrex.R

/** "You missed your 7:00 alarm" — one notification per missed alarm, with the reason. */
object MissedNotice {
    private const val CHANNEL = "missed"

    fun show(c: Context, id: Long, time: String, label: String, why: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.channel_missed), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            c,
            6,
            Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        nm.notify(
            (1000 + id).toInt(),
            NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(if (label.isNotBlank()) c.getString(R.string.missed_title_label, time, label) else c.getString(R.string.missed_title, time))
                .setContentText(c.getString(R.string.missed_text, why))
                .setLargeIcon(runCatching { BitmapFactory.decodeResource(c.resources, R.drawable.sunrex_betrayed) }.getOrNull()) // D3; never blocks the notice
                .setStyle(NotificationCompat.BigTextStyle().bigText(c.getString(R.string.missed_big, why)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}
