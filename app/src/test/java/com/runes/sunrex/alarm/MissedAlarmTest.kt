package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissedAlarmTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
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
}
