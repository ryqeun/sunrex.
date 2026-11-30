package com.runes.sunrex.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Fires at alarm time (ACTION_RING) and again 60 s later (ACTION_BACKUP). */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, 0)
        val at = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty()
        // Backup only rings if the first ring never started.
        if (intent.action == ACTION_BACKUP && RingLog.hasStarted(context, id, at)) return
        val service = Intent(context, RingService::class.java)
            .putExtra(AlarmScheduler.EXTRA_ID, id)
            .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)
            .putExtra(AlarmScheduler.EXTRA_LABEL, label)
        ContextCompat.startForegroundService(context, service)
    }

    companion object {
        const val ACTION_RING = "com.runes.sunrex.RING"
        const val ACTION_BACKUP = "com.runes.sunrex.BACKUP"
    }
}
