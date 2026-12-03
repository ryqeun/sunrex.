package com.runes.sunrex.alarm

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Android 15+ refuses a media-playback foreground start right after boot: the ring goes on as system-exempted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RingForegroundTest {
    class Refusing : Service() {
        val types = mutableListOf<Int>()
        override fun onBind(intent: Intent?): IBinder? = null
        override fun startForeground(id: Int, notification: Notification, type: Int) {
            types += type
            if (type ==
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            ) {
                throw IllegalStateException("FGS type mediaPlayback not allowed to start from BOOT_COMPLETED!")
            }
        }
    }

    @Test
    fun fallsBackToSystemExempted() {
        val s = Robolectric.buildService(Refusing::class.java).create().get()
        RingForeground.start(s, 1, NotificationCompat.Builder(s, "x").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).build())
        assertEquals(listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED), s.types)
    }
}
