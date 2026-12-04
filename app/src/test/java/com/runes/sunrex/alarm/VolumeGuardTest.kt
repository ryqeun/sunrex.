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
    fun edgesAndLog() { // CORE-20
        set(max - 1)
        assertFalse(VolumeGuard.hold(context, max - 1)) // unchanged: nothing to do
        assertTrue(VolumeGuard.hold(context, max)) // one step lower: put back
        assertEquals(max, VolumeGuard.level(context))
        assertFalse(VolumeGuard.hold(context, 0)) // ring level 0 is never "lowered"
        var log = ""
        repeat(50) {
            log = EventLog.read(context)
            if (log.contains("put back to $max")) return@repeat
            Thread.sleep(20)
        }
        assertTrue(log, log.contains("alarm volume lowered to ${max - 1} while ringing: put back to $max"))
    }

    @Test
    fun equalAndZeroLevels() { // CORE-29: the `now >= level` / `< 0` edges, one step at a time
        set(3)
        assertFalse("same level: nothing to put back", VolumeGuard.hold(context, 3))
        assertEquals(3, VolumeGuard.level(context))
        assertTrue("one step lower", VolumeGuard.hold(context, 4))
        assertEquals(4, VolumeGuard.level(context))
        set(0)
        assertTrue("muted to 0 while ringing at 1: put back", VolumeGuard.hold(context, 1))
        assertEquals(1, VolumeGuard.level(context))
        set(0)
        assertFalse("ring level 0, stream 0: equal", VolumeGuard.hold(context, 0))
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
