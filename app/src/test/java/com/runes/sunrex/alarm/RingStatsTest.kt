package com.runes.sunrex.alarm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** G1: per-day counters for real alarms only, kept 30 days, summed into the Copy log score line. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingStatsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val day = 86_400_000L

    @Before fun reset() {
        DeviceStorage.prefs(context, "ring_stats").edit().clear().commit()
    }

    @Test
    fun countsRealAlarmsOnly() {
        val now = System.currentTimeMillis()
        RingStats.rang(context, 3, now, 800)
        RingStats.rang(context, 4, now - day, 9_000)
        RingStats.missed(context, 5, now - 2 * day)
        RingStats.screen(context, 3, now, true)
        RingStats.screen(context, 4, now - day, false)
        RingStats.rang(context, AlarmScheduler.TEST_ID, now, 0)
        RingStats.rang(context, AlarmScheduler.snoozeId(3), now, 0)
        RingStats.screen(context, AlarmScheduler.TEST_ID, now, true)
        assertEquals("30 days: 1/3 on time (1 late, 1 missed), screen 1/2", RingStats.summary(context))
    }

    @Test
    fun dropsDaysOlderThan30() {
        val now = System.currentTimeMillis()
        RingStats.rang(context, 1, now - 40 * day, 0)
        RingStats.rang(context, 1, now - 29 * day, 0)
        RingStats.rang(context, 1, now, 0)
        assertEquals(2, RingStats.totals(context)[RingStats.Kind.DUE.ordinal])
    }

    @Test
    fun scoreHeadsTheLog() {
        RingStats.rang(context, 1, System.currentTimeMillis(), 0)
        assertTrue(EventLog.read(context).startsWith("Score, 30 days: 1/1 on time, screen 0/0\n"))
    }
}
