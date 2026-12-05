package com.runes.sunrex.alarm

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioManager

/** An alarm stream that can be read but not set (fixed-volume phones, DND access rules: setStreamVolume throws). */
@Implements(AudioManager::class)
class RefusingAudioManager : ShadowAudioManager() {
    @Implementation
    override fun setStreamVolume(streamType: Int, index: Int, flags: Int) = throw SecurityException("refused")

    @Implementation
    override fun getStreamVolume(streamType: Int) = 2
}

/** CORE-43: a lowered alarm volume that can't be put back is logged and reported as not put back, never a crash. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [RefusingAudioManager::class])
class VolumeRefusedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun volumeThatCantBePutBackIsReportedNotHeld() {
        val line = "alarm volume lowered to 2, could not put back: java.lang.SecurityException: refused"
        val before = EventLog.read(context).split(line).size
        assertFalse(VolumeGuard.hold(context, 5))
        assertEquals(before + 1, EventLog.read(context).split(line).size)
    }
}
