package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.ui.RingActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissionProgressTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun progressBelongsToOneRingOnly() {
        val ring = MissionProgress.key(3, 1_000)
        assertEquals(0, MissionProgress.load(context, ring))
        MissionProgress.save(context, ring, 2)
        assertEquals(2, MissionProgress.load(context, ring))
        assertEquals("another ring starts from zero", 0, MissionProgress.load(context, MissionProgress.key(3, 2_000)))
    }

    /** Weekly e2e 50701399028: Android restored the ring screen 28 s before the ring service came back. */
    @Test
    fun ringScreenBackBeforeItsRingKeepsTheSolvedSums() {
        val ring = MissionProgress.key(3, 1_000)
        MissionProgress.save(context, ring, 1)
        RingState.ringing.value = false // a new process: no ring known yet
        RingState.alarmId = 0
        RingState.dueAt = 0
        Robolectric.buildActivity(RingActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, MissionProgress.load(context, ring))
    }

    /** The service couldn't start: the notification rings and this screen alone knows the alarm, from its intent. */
    @Test
    fun fallbackRingKeepsItsProgressToo() {
        val ring = MissionProgress.key(5, 9_000)
        MissionProgress.save(context, MissionProgress.key(3, 1_000), 2) // an older ring's
        RingState.ringing.value = false
        RingState.alarmId = 0
        RingState.dueAt = 0
        val intent = Intent(context, RingActivity::class.java).putExtra(AlarmScheduler.EXTRA_ID, 5L).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 9_000L)
        Robolectric.buildActivity(RingActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ring, DeviceStorage.prefs(context, "mission").getString("key", null))
    }
}
