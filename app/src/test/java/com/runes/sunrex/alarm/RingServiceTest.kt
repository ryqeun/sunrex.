package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audio get() = context.getSystemService(AudioManager::class.java)

    @Before fun setUp() {
        AppDatabase.resetForTest()
        RingState.ringing.value = false
        // Every sound "exists" with 1 s of audio, so the built-in path is used without real decoding.
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
    }

    @After fun tearDown() = AppDatabase.resetForTest()

    private fun ring(id: Long, at: Long, label: String) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label)

    private fun stop() = Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)

    @Test
    fun wakeLockAndVolumeAreRestoredWhenRingingStops() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0) // too quiet: should be raised, then restored
        val c = Robolectric.buildService(RingService::class.java, ring(1, 60_000, "a")).create().startCommand(0, 1)
        assertTrue(RingState.ringing.value)
        assertEquals(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), audio.getStreamVolume(AudioManager.STREAM_ALARM))
        val lock = RingService::class.java.getDeclaredField("wakeLock").apply { isAccessible = true }
            .get(c.get()) as PowerManager.WakeLock // the service's own ring lock, not the media player's
        assertTrue(lock.isHeld)

        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertFalse(RingState.ringing.value)
        assertFalse(lock.isHeld)
        assertEquals(1, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun sameMinuteMergesAndLaterAlarmQueues() {
        val minute = 120_000L
        val c = Robolectric.buildService(RingService::class.java, ring(1, minute, "first")).create().startCommand(0, 1)
        c.withIntent(ring(2, minute + 5_000, "twin")).startCommand(0, 2)      // same minute: merged
        c.withIntent(ring(3, minute + 60_000, "second")).startCommand(0, 3)   // next minute: queued
        assertEquals("first", RingState.label.value)
        assertTrue(RingLog.hasStarted(context, 2, minute + 5_000))
        assertFalse(RingLog.hasStarted(context, 3, minute + 60_000))

        c.withIntent(stop()).startCommand(0, 4) // mission done: the queued alarm rings now
        assertTrue(RingState.ringing.value)
        assertEquals("second", RingState.label.value)
        assertTrue(RingLog.hasStarted(context, 3, minute + 60_000))

        c.withIntent(stop()).startCommand(0, 5).destroy()
        assertFalse(RingState.ringing.value)
    }
}
