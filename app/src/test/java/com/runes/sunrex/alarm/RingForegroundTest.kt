package com.runes.sunrex.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.junit.After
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
    class Plain : Service() {
        override fun onBind(intent: Intent?): IBinder? = null
    }

    private val real = RingForeground.starter

    @After
    fun restore() {
        RingForeground.starter = real
    }

    @Test
    fun fallsBackToSystemExempted() {
        val types = mutableListOf<Int>()
        RingForeground.starter = { _, _, _, type ->
            types += type
            check(type != ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) { "FGS type mediaPlayback not allowed to start from BOOT_COMPLETED!" }
        }
        val s = Robolectric.buildService(Plain::class.java).create().get()
        RingForeground.start(s, 1, NotificationCompat.Builder(s, "x").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).build())
        assertEquals(listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED), types)
    }
}
