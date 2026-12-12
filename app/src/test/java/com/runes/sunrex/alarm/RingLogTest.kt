package com.runes.sunrex.alarm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** L3: the started and done lists keep each of the last 8 times, once, and forget older ones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingLogTest {
    private val c: Context = ApplicationProvider.getApplicationContext()

    @Before fun clear() {
        DeviceStorage.prefs(c, "ring_log").edit().clear().commit()
    }

    @Test
    fun eachOfTheLastEightStartsIsRemembered() {
        (1L..8L).forEach { RingLog.markStarted(c, 5, it) }
        (1L..8L).forEach { assertTrue("start $it", RingLog.hasStarted(c, 5, it)) }
        RingLog.markStarted(c, 5, 9)
        assertFalse(RingLog.hasStarted(c, 5, 1))
        (2L..9L).forEach { assertTrue("start $it", RingLog.hasStarted(c, 5, it)) }
        assertFalse(RingLog.hasStarted(c, 6, 9)) // another alarm
    }

    @Test
    fun aRepeatedStartIsKeptOnceAndDoesNotPushOthersOut() {
        (1L..7L).forEach { RingLog.markStarted(c, 5, it) }
        repeat(3) { RingLog.markStarted(c, 5, 7) }
        RingLog.markStarted(c, 5, 8)
        (1L..8L).forEach { assertTrue("start $it", RingLog.hasStarted(c, 5, it)) }
    }

    @Test
    fun eachOfTheLastEightDoneTimesIsRemembered() {
        (1L..7L).forEach { assertTrue(RingLog.markDone(c, 5, it)) }
        repeat(3) { RingLog.markDone(c, 5, 7) }
        assertTrue(RingLog.markDone(c, 5, 8))
        (1L..8L).forEach { assertTrue("done $it", RingLog.isDone(c, 5, it)) }
        RingLog.markDone(c, 5, 9)
        assertFalse(RingLog.isDone(c, 5, 1))
        (2L..9L).forEach { assertTrue("done $it", RingLog.isDone(c, 5, it)) }
        assertFalse(RingLog.isDone(c, 6, 9))
    }
}
