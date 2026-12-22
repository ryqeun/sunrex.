package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** G4: the quiet "next alarm" service starts for the earliest armed alarm, shows its time, and stops with none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StandbyServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val app get() = shadowOf(context as android.app.Application)

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        DeviceStorage.prefs(context, "scheduler").edit().clear().commit()
    }

    @After fun close() = AppDatabase.reset()

    @Test
    fun startsForTheEarliestAlarmAndStopsWithNone() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        dao.upsert(Alarm(hour = 7, minute = 0))
        dao.upsert(Alarm(hour = 9, minute = 0, enabled = false))
        StandbyService.update(context)
        val started = app.nextStartedService
        assertEquals(StandbyService::class.java.name, started.component!!.className)
        assertEquals(AlarmScheduler.nextTrigger(7, 0, 0), started.getLongExtra("next", 0))

        dao.getAll().forEach { dao.delete(it) }
        StandbyService.update(context)
        assertEquals(StandbyService::class.java.name, app.nextStoppedService.component!!.className)
    }

    @Test
    fun aSkippedRingIsNotTheNextAlarm() = runBlocking {
        val next = AlarmScheduler.nextTrigger(7, 0, 0b1111111)
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 7, minute = 0, days = 0b1111111, skipAt = next))
        StandbyService.update(context)
        assertEquals(AlarmScheduler.nextRing(7, 0, 0b1111111, next), app.nextStartedService.getLongExtra("next", 0))
    }

    /** A5: a build made with STANDBY_SERVICE=off never starts it; shipped builds have it on. */
    @Test
    fun switchedOffBuildStartsNothing() = runBlocking {
        assertTrue(com.runes.sunrex.BuildConfig.STANDBY_SERVICE) // the default build, as shipped
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 7, minute = 0))
        StandbyService.enabled = false
        try {
            StandbyService.update(context)
            assertEquals(null, app.nextStartedService)
        } finally {
            StandbyService.enabled = true
        }
    }

    @Test
    fun showsTheNextAlarmTime() {
        val c = Robolectric.buildService(StandbyService::class.java, Intent().putExtra("next", 0L)).create().startCommand(0, 1)
        val n = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertTrue(n.extras.getString(NotificationCompat.EXTRA_TITLE).orEmpty().isNotBlank())
        assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        c.destroy()
    }
}
