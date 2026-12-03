package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** H1: lowering the alarm stream while ringing is undone at once; raising it is left alone; nothing after the ring. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VolumeGuardTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val max get() = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)

    private fun set(v: Int) = audio.setStreamVolume(AudioManager.STREAM_ALARM, v, 0)

    @Test
    fun lowerIsPutBackHigherIsKept() {
        set(max - 2)
        assertTrue(VolumeGuard.hold(context, max))
        assertEquals(max, VolumeGuard.level(context))
        assertFalse(VolumeGuard.hold(context, max - 3)) // above the ring level: the user's choice
        assertFalse(VolumeGuard.hold(context, -1)) // not ringing
    }

    @Test
    fun volumeBroadcastTriggersTheHold() {
        var level = max
        val watch = VolumeGuard.watch(context) { level }
        set(1)
        watch.onReceive(context, Intent(VolumeGuard.ACTION).putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_ALARM))
        assertEquals(max, VolumeGuard.level(context))
        set(1)
        watch.onReceive(context, Intent(VolumeGuard.ACTION).putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC))
        assertEquals(1, VolumeGuard.level(context)) // another stream: not ours
        level = -1
        context.unregisterReceiver(watch)
    }
}
