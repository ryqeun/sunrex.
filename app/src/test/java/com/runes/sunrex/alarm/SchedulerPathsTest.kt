package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** G4: scheduler paths used before first unlock, by snooze, the test alarm and the "Still up?" check; the alarm receiver. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchedulerPathsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val nm get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")
    private val scheduler get() = AlarmScheduler(context)

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
    }

    @After fun close() = AppDatabase.reset()

    @Test
    fun snapshotRearmsOnlyFutureAlarms() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong("at_1", now + 3_600_000).putString("label_1", "work").putLong("at_2", now - 60_000).commit()
        scheduler.rearmFromSnapshot()
        assertEquals(2, am.scheduledAlarms.size) // ring + backup of #1 only
        assertTrue(EventLog.read(context).contains("re-armed 1 alarm(s) from snapshot") || waitLog("re-armed 1 alarm(s)"))
    }

    @Test
    fun lockedRingArmsTheNextDayOrSwitchesOffAOneTimeAlarm() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val daily = dao.upsert(Alarm(hour = 7, minute = 0, days = 127, label = "daily"))
        val once = dao.upsert(Alarm(hour = 8, minute = 0, label = "once"))
        scheduler.schedule(dao.get(daily)!!)
        scheduler.schedule(dao.get(once)!!)
        val before = prefs.getLong("at_$daily", 0)

        scheduler.scheduleNextLocked(daily)
        assertEquals(before, prefs.getLong("at_$daily", 0)) // same next 07:00 (computed from the snapshot)
        scheduler.scheduleNextLocked(once)
        assertFalse(prefs.contains("at_$once"))
        assertTrue(prefs.getBoolean("disable_$once", false))

        scheduler.rescheduleAll() // unlocked: the one-time alarm is switched off in the database
        assertFalse(dao.get(once)!!.enabled)
        assertFalse(prefs.contains("disable_$once"))
    }

    @Test
    fun snoozeTestAndWakeCheckSlots() {
        val at = scheduler.scheduleSnooze(Snooze(5, 2, 10, 0), "work", Sounds.DEFAULT.id)
        assertTrue(at - System.currentTimeMillis() in 9 * 60_000L..10 * 60_000L)
        assertTrue(prefs.contains("at_${AlarmScheduler.snoozeId(5)}"))

        val test = scheduler.scheduleTest()
        assertEquals(test, AlarmScheduler.pendingTest(context))

        scheduler.scheduleWakeCheck()
        scheduler.scheduleWakeRing()
        assertTrue(prefs.contains("at_${AlarmScheduler.WAKE_ID}"))
        val n = am.scheduledAlarms.size
        scheduler.confirmAwake()
        assertFalse(prefs.contains("at_${AlarmScheduler.WAKE_ID}"))
        assertEquals(n - 3, am.scheduledAlarms.size) // the check and the re-ring (+ its backup) are gone

        scheduler.cancel(AlarmScheduler.snoozeId(5))
        assertFalse(prefs.contains("at_${AlarmScheduler.snoozeId(5)}"))
    }

    @Test
    fun aTestAlarmCanBeSoonerAndCalledOff() {
        val before = am.scheduledAlarms.size
        val at = scheduler.scheduleTest(10_000)
        assertTrue(at - System.currentTimeMillis() in 8_000L..10_000L)
        assertEquals(before + 2, am.scheduledAlarms.size) // the ring and its backup

        scheduler.cancelTest()
        assertEquals(before, am.scheduledAlarms.size)
        assertEquals(0L, AlarmScheduler.pendingTest(context))
        assertFalse(prefs.contains("at_${AlarmScheduler.TEST_ID}"))
    }

    private fun handle(c: Context, i: Intent) = AlarmReceiver().handle(c, i)

    private fun ring(action: String, id: Long, at: Long) = Intent(action).putExtra(AlarmScheduler.EXTRA_ID, id)
        .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, "work")

    @Test
    fun receiverStartsTheRingOrFallsBackToAnAlarmNotification() {
        val app = shadowOf(context as android.app.Application)
        val at = System.currentTimeMillis()
        handle(context, ring(AlarmReceiver.ACTION_RING, 9, at))
        assertEquals(9L, app.nextStartedService.getLongExtra(AlarmScheduler.EXTRA_ID, 0))

        RingLog.markStarted(context, 9, at)
        handle(context, ring(AlarmReceiver.ACTION_BACKUP, 9, at)) // already ringing: the backup does nothing
        assertEquals(null, app.nextStartedService)

        val blocked = object : ContextWrapper(context) {
            override fun startForegroundService(service: Intent) = throw IllegalStateException("not allowed")
        }
        handle(blocked, ring(AlarmReceiver.ACTION_RING, 10, at))
        assertTrue(nm.allNotifications.any { it.channelId == AlarmReceiver.FALLBACK_CHANNEL })
    }

    @Test
    fun wakeCheckShowsStillUpAndArmsTheReRing() {
        handle(context, Intent(AlarmReceiver.ACTION_WAKE_CHECK))
        assertTrue(nm.allNotifications.any { it.channelId == AlarmReceiver.WAKE_CHANNEL })
        assertTrue(prefs.contains("at_${AlarmScheduler.WAKE_ID}"))
    }

    private fun waitLog(s: String) = (1..100).any { EventLog.read(context).contains(s) || false.also { Thread.sleep(20) } }
}
