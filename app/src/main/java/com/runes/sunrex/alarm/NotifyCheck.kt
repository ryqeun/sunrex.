package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.content.Context

/**
 * The user can switch off all of Sunrex's notifications, or just the "Ringing alarms" channel, while the app-level
 * permission still looks granted. Either one hides the ringing notification and its full-screen route.
 */
object NotifyCheck {
    /** Null when alarm notifications can show, otherwise what is switched off (for the event log). */
    fun problem(c: Context): String? {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return "all Sunrex notifications are OFF"
        val ch = nm.getNotificationChannel(RingService.CHANNEL_ID) ?: return null.also { RingService.ensureChannel(c) }
        if (ch.importance == NotificationManager.IMPORTANCE_NONE) return "the 'Ringing alarms' notification channel is OFF"
        return null
    }
}
