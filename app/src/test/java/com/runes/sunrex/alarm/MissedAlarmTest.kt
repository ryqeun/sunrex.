package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissedAlarmTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val log = LogSince(context) // only this test's lines (EventLog is process-wide)
    private val nm get() = context.getSystemService(NotificationManager::class.java)

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    private fun missedTexts() = shadowOf(nm).allNotifications.map {
        "${it.extras.getString(NotificationCompat.EXTRA_TITLE)} | ${it.extras.getString(NotificationCompat.EXTRA_TEXT)}"
    }

    @Test
    fun clockMovedForwardPastAnAlarmGivesOneMissedNotice() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val alarm = Alarm(hour = 7, minute = 0, days = 127, label = "Work")
        val id = dao.upsert(alarm)
        val scheduler = AlarmScheduler(context)
        scheduler.schedule(alarm.copy(id = id))
        // Pretend that ring was due 10 minutes ago and never rang (the user moved the clock past it).
        DeviceStorage.prefs(context, "scheduler").edit().putLong("at_$id", System.currentTimeMillis() - 10 * 60_000).commit()

        scheduler.rescheduleAll(cause = "TIME_SET")
        val texts = missedTexts()
        assertEquals(texts.toString(), 1, texts.size)
        assertTrue(texts[0], texts[0].contains("You missed your") && texts[0].contains("(Work)"))
        assertTrue(texts[0], texts[0].contains("clock or time zone changed"))

        scheduler.rescheduleAll(cause = "TIME_SET") // reported once, not again
        assertEquals(1, missedTexts().size)
    }

    @Test
    fun alarmThatRangIsNotMissed() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val alarm = Alarm(hour = 7, minute = 0, days = 127)
        val id = dao.upsert(alarm)
        val scheduler = AlarmScheduler(context)
        scheduler.schedule(alarm.copy(id = id))
        val past = System.currentTimeMillis() - 10 * 60_000
        DeviceStorage.prefs(context, "scheduler").edit().putLong("at_$id", past).commit()
        RingLog.markStarted(context, id, past)

        scheduler.rescheduleAll(cause = "TIME_SET")
        assertEquals(0, missedTexts().size)
    }

    @Test
    fun concurrentReschedulesReportAMissedAlarmOnce() = runBlocking {
        // CORE-33 e2e 'escape' (API 37, run 47411826771): app start ran rescheduleAll twice in the same ms after a
        // force-stop: two MISSED lines, two ERASED lines, the missed alarm counted twice in the score.
        val dao = AppDatabase.get(context).alarmDao()
        repeat(15) { round ->
            dao.getAll().forEach { dao.delete(it) }
            DeviceStorage.prefs(context, "scheduler").edit().clear().commit()
            DeviceStorage.prefs(context, "ring_stats").edit().clear().commit()
            nm.cancelAll()
            // ids far from other tests': the event log file outlives a test (RingServiceTest looks for "MISSED #15")
            val alarm = Alarm(id = 9_000L + round, hour = 7, minute = 0, days = 127, label = "Race")
            val id = dao.upsert(alarm)
            AlarmScheduler(context).schedule(alarm.copy(id = id))
            DeviceStorage.prefs(context, "scheduler").edit().putLong("at_$id", System.currentTimeMillis() - 10 * 60_000).commit()

            (1..4).map { async(Dispatchers.IO) { AlarmScheduler(context).rescheduleAll(cause = "TIME_SET") } }.awaitAll()

            val missed = RingStats.totals(context)[RingStats.Kind.MISSED.ordinal]
            assertEquals("round $round: missed counted once", 1, missed)
            assertEquals("round $round: one notice", 1, missedTexts().size)
        }
    }

    @Test
    fun forceStopThatKeepsPendingIntentsIsStillDetected() = runBlocking {
        // CORE-33: Android 8 (e2e API 26) removes a force-stopped app's alarms but keeps its PendingIntents.
        val am = context.getSystemService(android.app.AlarmManager::class.java)
        val dao = AppDatabase.get(context).alarmDao()
        val alarm = Alarm(id = 9_100L, hour = 7, minute = 0, days = 127, label = "Kept")
        dao.upsert(alarm)
        val scheduler = AlarmScheduler(context)
        scheduler.schedule(alarm)
        scheduler.rescheduleAll()
        assertTrue("armed and listed: not killed", !scheduler.wasKilled())

        // Android cancels the alarms, not the PendingIntents (AlarmManager.cancel leaves the PendingIntent alive).
        shadowOf(am).scheduledAlarms.mapNotNull { it.operation }.forEach { am.cancel(it) }
        assertEquals(null, am.nextAlarmClock)
        scheduler.rescheduleAll()
        assertTrue("erased alarms flagged as a force-close", scheduler.wasKilled())
        assertTrue(log.exactly("alarms were ERASED without a reboot"))
        scheduler.clearKilled()

        // Re-armed now: the next check is quiet again.
        scheduler.rescheduleAll()
        assertTrue("re-armed: not flagged again", !scheduler.wasKilled())
    }

    @Test
    fun anotherAppsEarlierAlarmClockIsNoForceClose() = runBlocking {
        val am = context.getSystemService(android.app.AlarmManager::class.java)
        val dao = AppDatabase.get(context).alarmDao()
        val alarm = Alarm(id = 9_200L, hour = 7, minute = 0, days = 127, label = "Mine")
        dao.upsert(alarm)
        val scheduler = AlarmScheduler(context)
        scheduler.schedule(alarm)
        // Another app's alarm clock 1 min from now is what Android rings next; ours is still armed.
        val other = android.app.PendingIntent.getBroadcast(context, 77, android.content.Intent("other.app.ALARM"), android.app.PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(android.app.AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 60_000, null), other)
        scheduler.rescheduleAll()
        assertTrue(!scheduler.wasKilled())
    }
}
