package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** RELIABILITY 80: a row with an impossible time (hour 99, from a damaged restore) crashes nothing; the next alarm is armed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DamagedAlarmTest {
    @Test
    fun aDamagedRowDoesNotStopTheOthers() = runBlocking {
        val c: Context = ApplicationProvider.getApplicationContext()
        val dao = AppDatabase.get(c).alarmDao()
        dao.upsert(Alarm(id = 8_001L, hour = 99, minute = 75, days = 128))
        dao.upsert(Alarm(id = 8_002L, hour = 6, minute = 15, days = 127))
        AlarmScheduler(c).rescheduleAll()
        val armed = shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertTrue(armed.any { shadowOf(it.operation).savedIntent.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == 8_002L })
        assertEquals("23:59", clockText(99, 75, is24 = true))
    }
}
