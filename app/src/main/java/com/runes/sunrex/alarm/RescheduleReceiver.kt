package com.runes.sunrex.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reboot, clock change, time-zone change, app update: schedule everything again. */
class RescheduleReceiver : BroadcastReceiver() {
    companion object {
        private const val FAKE_BOOT_AFTER_MS = 10 * 60_000L
        private const val KILLED = "killed"
        private fun prefs(c: Context) = c.getSharedPreferences("reschedule", Context.MODE_PRIVATE)
        fun wasKilled(c: Context) = prefs(c).getBoolean(KILLED, false)
        fun clearKilled(c: Context) = prefs(c).edit().putBoolean(KILLED, false).apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        EventLog.add(context, "reschedule after ${intent.action?.substringAfterLast('.')}")
        // A "boot" long after the real boot means the phone force-stopped Sunrex, which erases every alarm.
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && SystemClock.elapsedRealtime() > FAKE_BOOT_AFTER_MS) {
            EventLog.add(context, "NOT a real reboot: phone force-stopped Sunrex and erased its alarms")
            prefs(context).edit().putBoolean(KILLED, true).apply()
        }
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmScheduler(context).rescheduleAll()
            } finally {
                result.finish()
            }
        }
    }
}
