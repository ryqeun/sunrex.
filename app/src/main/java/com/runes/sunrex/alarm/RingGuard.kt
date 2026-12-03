package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.runes.sunrex.MainActivity

/**
 * While ringing: an alarm [GUARD_MS] ahead, pushed back by the ring service every 10 s. It only fires if the app
 * died mid-ring, and then rings again at once (Android may wait a minute or more to restart a killed service).
 */
object RingGuard {
    const val GUARD_MS = 30_000L
    private const val CODE = -1001

    fun arm(c: Context, ring: Intent, inMs: Long = GUARD_MS) {
        val show = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            c.getSystemService(AlarmManager::class.java)
                .setAlarmClock(AlarmManager.AlarmClockInfo(System.currentTimeMillis() + inMs, show), intent(c, ring))
        } catch (e: SecurityException) {
            EventLog.add(c, "could not arm the ring guard: $e")
        }
    }

    fun cancel(c: Context) = c.getSystemService(AlarmManager::class.java).cancel(intent(c, null))

    private fun intent(c: Context, ring: Intent?) = PendingIntent.getBroadcast(
        c,
        CODE,
        Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RESUME).also { if (ring != null) it.putExtras(ring) },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
