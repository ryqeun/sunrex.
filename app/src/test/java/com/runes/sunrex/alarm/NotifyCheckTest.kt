package com.runes.sunrex.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** B3: notifications switched off at app or channel level are caught even when the permission looks granted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifyCheckTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = context.getSystemService(NotificationManager::class.java)

    @Test
    fun okByDefault() {
        assertNull(NotifyCheck.problem(context))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(RingService.CHANNEL_ID).importance)
    }

    @Test
    fun allNotificationsOff() {
        shadowOf(nm).setNotificationsEnabled(false)
        assertTrue(NotifyCheck.problem(context)!!.contains("all Sunrex notifications"))
    }

    @Test
    fun ringingChannelOff() {
        // What the user's switch leaves behind: the channel exists with importance NONE.
        nm.createNotificationChannel(NotificationChannel(RingService.CHANNEL_ID, "Ringing alarms", NotificationManager.IMPORTANCE_NONE))
        assertEquals("the 'Ringing alarms' notification channel is OFF", NotifyCheck.problem(context))
    }
}
