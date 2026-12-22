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
            Intent.ACTION_MY_PACKAGE_REPLACED,
            EXACT_ALARM_GRANTED,
            Intent.ACTION_LOCALE_CHANGED
        )
        private const val MAX_ACTION = 80 // another app picks this text: one short line in the log, no more
        const val EXACT_ALARM_GRANTED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val result: PendingResult? = goAsync() // null outside a real delivery (a direct call)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(context, intent)
            } catch (e: Exception) {
                EventLog.add(context, "reschedule after ${intent.action} FAILED: $e") // never crash the process here
            } finally {
                result?.finish()
            }
        }
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        // Exported only so the system can deliver these; anything else (e.g. another app poking us) is ignored.
        if (intent.action !in SYSTEM_ACTIONS) {
            val said = intent.action?.filter { it >= ' ' }?.take(MAX_ACTION)
            return EventLog.add(context, "ignored unexpected broadcast: $said")
        }
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
            // Notification texts and channel names are localized: show them in the new language.
            EventLog.add(context, "language changed: refreshing notifications")
            RingService.ensureChannel(context)
            return StandbyService.update(context)
        }
        EventLog.add(context, "reschedule after ${intent.action?.substringAfterLast('.')}")
        AlarmScheduler(context).rescheduleAll(
            // An update or a revoked-then-granted exact-alarm permission drops alarms legitimately.
            detectKill = intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && intent.action != EXACT_ALARM_GRANTED,
            cause = intent.action?.substringAfterLast('.')
        )
    }
}
