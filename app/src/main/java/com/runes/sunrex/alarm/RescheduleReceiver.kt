package com.runes.sunrex.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reboot, clock change, time-zone change, app update: schedule everything again.
 * LOCKED_BOOT_COMPLETED arrives before the first unlock; then alarms are re-armed from the snapshot.
 */
class RescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        EventLog.add(context, "reschedule after ${intent.action?.substringAfterLast('.')}")
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmScheduler(context).rescheduleAll(
                    detectKill = intent.action != Intent.ACTION_MY_PACKAGE_REPLACED,
                    cause = intent.action?.substringAfterLast('.'),
                )
            } finally {
                result.finish()
            }
        }
    }
}
