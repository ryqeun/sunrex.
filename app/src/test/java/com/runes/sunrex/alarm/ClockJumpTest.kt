package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A2: an alarm the clock was moved past (by real time not yet due) rings at once instead of being reported missed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClockJumpTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager get() = context.getSystemService(AlarmManager::class.java)
    private val am get() = shadowOf(manager)
    private val nm get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")
    private val scheduler get() = AlarmScheduler(context)

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    @After fun close() = AppDatabase.reset()

    private fun count(line: String) = EventLog.read(context).split(line).size - 1
    private fun catchUps(): List<Pair<Long, Intent>> = am.scheduledAlarms
        .map { it.triggerAtTime to shadowOf(it.operation as PendingIntent).savedIntent }
        .filter { it.second.action == AlarmReceiver.ACTION_CATCH_UP }

    /** As if the alarms were armed when the wall clock read [jumpMs] earlier, [realMs] of real time ago. */
    private fun clockMoved(jumpMs: Long, realMs: Long = 10_000) {
        prefs.edit().putLong("armed_at", System.currentTimeMillis() - jumpMs - realMs)
            .putLong("armed_elapsed", SystemClock.elapsedRealtime() - realMs).commit()
    }

    private suspend fun alarmDue(minutesAgo: Long): Pair<Long, Long> {
        val dao = AppDatabase.get(context).alarmDao()
        val id = dao.upsert(Alarm(hour = 7, minute = 0, days = 127, label = "work"))
        scheduler.schedule(dao.get(id)!!)
        val at = System.currentTimeMillis() - minutesAgo * 60_000
        prefs.edit().putLong("at_$id", at).commit()
        return id to at
    }

    @Test
    fun clockMovedPastAnArmedAlarmRingsItNow() = runBlocking {
        val (id, at) = alarmDue(30)
        clockMoved(2 * 60 * 60_000L)
        val logged = count("clock moved past #$id")
        scheduler.rescheduleAll(cause = "TIME_SET")
        val (trigger, i) = catchUps().single()
        assertTrue(trigger - System.currentTimeMillis() in 0L..5_000L)
        assertEquals(id, i.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(at, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)) // the ring keeps its own due time
        assertEquals("work", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals(logged + 1, count("clock moved past #$id"))
        assertTrue(nm.allNotifications.isEmpty()) // no missed notice
        // Its next day is armed as usual, on its own slot.
        assertTrue(prefs.getLong("at_$id", 0) > System.currentTimeMillis())
    }

    @Test
    fun clockMovedPastAPendingSnoozeRingsItNow() = runBlocking {
        scheduler.scheduleSnooze(Snooze(4, 3, 10, 0), "nap", "siren")
        val sid = AlarmScheduler.snoozeId(4)
        val at = System.currentTimeMillis() - 5 * 60_000
        prefs.edit().putLong("at_$sid", at).commit()
        clockMoved(20 * 60_000L)
        scheduler.rescheduleAll(cause = "TIME_SET")
        val (_, i) = catchUps().single()
        assertEquals(sid, i.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals("siren", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(4, 3, 10, 1), Snooze.from(i))
    }

    @Test
    fun alarmRealTimeAlreadyPassedIsStillReportedMissed() = runBlocking {
        alarmDue(30)
        clockMoved(0, realMs = 60 * 60_000L) // no jump: the hour really went by
        scheduler.rescheduleAll(cause = "TIME_SET")
        assertTrue(catchUps().isEmpty())
        assertEquals(1, nm.allNotifications.size)
    }

    @Test
    fun appStartOrRebootIsNotTreatedAsAClockChange() = runBlocking {
        alarmDue(30)
        clockMoved(2 * 60 * 60_000L)
        scheduler.rescheduleAll() // app start: no clock change broadcast
        assertTrue(catchUps().isEmpty())
        assertEquals(1, nm.allNotifications.size)

        context.getSystemService(NotificationManager::class.java).cancelAll()
        alarmDue(40)
        clockMoved(2 * 60 * 60_000L)
        prefs.edit().putInt("boot_count", -7).commit() // the monotonic clock restarted with the phone
        scheduler.rescheduleAll(cause = "TIME_SET")
        assertTrue(catchUps().isEmpty())
    }

    @Test
    fun alreadyStartedAlarmIsNotRungAgain() = runBlocking {
        val (id, at) = alarmDue(30)
        RingLog.markStarted(context, id, at)
        clockMoved(2 * 60 * 60_000L)
        scheduler.rescheduleAll(cause = "TIME_SET")
        assertTrue(catchUps().isEmpty())
    }

    @Test
    fun deletingTheAlarmDropsItsCatchUp() = runBlocking {
        val (id, _) = alarmDue(30)
        clockMoved(2 * 60 * 60_000L)
        scheduler.rescheduleAll(cause = "TIMEZONE_CHANGED")
        assertEquals(1, catchUps().size)
        scheduler.cancel(id)
        assertTrue(catchUps().isEmpty())
    }
}
