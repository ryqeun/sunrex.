package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RescheduleReceiverTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    private fun waitFor(what: String, cond: () -> Boolean) {
        repeat(200) {
            if (cond()) return
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        throw AssertionError("timed out: $what")
    }

    private fun send(action: String) = context.sendBroadcast(Intent(action).setPackage(context.packageName))

    /** B4: granting "Alarms & reminders" (Android 12) arms alarms right away, without opening the app. */
    @Test
    fun exactAlarmGrantRearmsEverything() = runBlocking {
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 6, minute = 15, days = 127, label = "grant"))
        assertTrue(am.scheduledAlarms.isEmpty())
        send("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
        waitFor("alarm armed") { am.scheduledAlarms.isNotEmpty() }
        assertTrue(EventLog.read(context).contains("reschedule after SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"))
        assertTrue("no false force-stop warning", !AlarmScheduler(context).wasKilled())
    }

    @Test
    fun localeChangeRefreshesNotificationsWithoutRescheduling() {
        send(Intent.ACTION_LOCALE_CHANGED)
        waitFor("logged") { EventLog.read(context).contains("language changed: refreshing notifications") }
    }
}
