package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * CORE-43: exact trigger times and slots of the scheduler's instance paths (snooze, test alarm, "Still up?" check and
 * its re-ring, cancel), so a wrong offset, a dropped backup or a dropped log line fails a test (pitest survivors).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchedulerTimesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")
    private val scheduler get() = AlarmScheduler(context)

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
    }

    @After fun close() = AppDatabase.reset()

    private fun triggers() = am.scheduledAlarms.map { it.triggerAtTime }.sorted()
    private fun near(want: Long, got: Long) = assertTrue("want ~$want, got $got", got in want - 2_000..want + 2_000)
    private fun logged(s: String) = (1..100).any { EventLog.read(context).contains(s) || false.also { Thread.sleep(20) } }

    @Test
    fun snoozeArmsRingAndBackupAtNowPlusMinutesInItsOwnSlot() {
        val start = System.currentTimeMillis()
        val at = scheduler.scheduleSnooze(Snooze(alarmId = 7, max = 3, minutes = 9, used = 1), "work", "builtin:beeps")
        near(start + 9 * 60_000L, at)
        assertEquals(listOf(at, at + AlarmScheduler.BACKUP_DELAY_MS), triggers())
        assertEquals(at, prefs.getLong("at_${AlarmScheduler.snoozeId(7)}", 0))
        assertTrue(logged("snoozed #7 for 9 min (2/3)"))
    }

    @Test
    fun testAlarmRingsInOneMinuteAndIsRemembered() {
        val start = System.currentTimeMillis()
        val at = scheduler.scheduleTest()
        near(start + 60_000L, at)
        assertEquals(listOf(at, at + AlarmScheduler.BACKUP_DELAY_MS), triggers())
        assertEquals(at, prefs.getLong("at_${AlarmScheduler.TEST_ID}", 0))
        assertEquals(at, prefs.getLong("test_at", 0))
    }

    @Test
    fun wakeCheckIsThreeMinutesOutAndLogged() {
        val start = System.currentTimeMillis()
        scheduler.scheduleWakeCheck()
        assertEquals(1, am.scheduledAlarms.size)
        near(start + AlarmScheduler.WAKE_CHECK_DELAY_MS, am.scheduledAlarms.single().triggerAtTime)
        assertTrue(logged("wake check scheduled in 3 min"))
    }

    @Test
    fun wakeRingIsOneMinuteOutWithBackupAndConfirmingCancelsBoth() {
        val start = System.currentTimeMillis()
        scheduler.scheduleWakeCheck()
        scheduler.scheduleWakeRing()
        val ring = prefs.getLong("at_${AlarmScheduler.WAKE_ID}", 0)
        near(start + AlarmScheduler.WAKE_CONFIRM_MS, ring)
        assertTrue(triggers().containsAll(listOf(ring, ring + AlarmScheduler.BACKUP_DELAY_MS)))
        assertEquals(3, am.scheduledAlarms.size)

        scheduler.confirmAwake()
        assertTrue(am.scheduledAlarms.isEmpty())
        assertEquals(0, prefs.getLong("at_${AlarmScheduler.WAKE_ID}", 0))
        assertTrue(logged("user confirmed awake"))
    }

    @Test
    fun cancelDropsRingBackupAndSnapshotOfThatAlarmOnly() {
        scheduler.scheduleSnooze(Snooze(alarmId = 1, max = 3, minutes = 5, used = 0), "a", "builtin:beeps")
        scheduler.scheduleTest()
        assertEquals(4, am.scheduledAlarms.size)

        scheduler.cancel(AlarmScheduler.snoozeId(1))
        assertEquals(2, am.scheduledAlarms.size)
        assertEquals(0, prefs.getLong("at_${AlarmScheduler.snoozeId(1)}", 0))
        assertEquals(null, prefs.getString("label_${AlarmScheduler.snoozeId(1)}", null))
        assertTrue(prefs.getLong("at_${AlarmScheduler.TEST_ID}", 0) > 0)
    }
}
