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
    private companion object {
        val SYSTEM_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Exported only so the system can deliver these; anything else (e.g. another app poking us) is ignored.
                if (intent.action !in SYSTEM_ACTIONS) return@launch EventLog.add(context, "ignored unexpected broadcast: ${intent.action}")
                EventLog.add(context, "reschedule after ${intent.action?.substringAfterLast('.')}")
                AlarmScheduler(context).rescheduleAll(
                    detectKill = intent.action != Intent.ACTION_MY_PACKAGE_REPLACED,
                    cause = intent.action?.substringAfterLast('.')
                )
            } finally {
                result.finish()
            }
        }
    }
}
