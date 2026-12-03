package com.runes.sunrex.alarm

import android.app.Notification
import android.app.Service
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat

/** Puts the ring service in the foreground, as media playback, or as "system exempted" where Android refuses that. */
object RingForeground {
    /** Swapped in tests: Service.startForeground(id, n, type) is final. */
    internal var starter: (Service, Int, Notification, Int) -> Unit = { s, id, n, type -> ServiceCompat.startForeground(s, id, n, type) }

    fun start(s: Service, id: Int, n: Notification) {
        val media = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        try {
            starter(s, id, n, media)
        } catch (e: IllegalStateException) {
            // Android 15+ refuses "media playback" in the first minutes after boot (crash seen on API 37 with an alarm
            // due right after a reboot). Alarm apps may run as "system exempted" (exact-alarm permission): ring as that.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) throw e
            starter(s, id, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            EventLog.add(s, "ring service runs as system-exempted: media playback refused (${e.javaClass.simpleName})")
        }
    }
}
