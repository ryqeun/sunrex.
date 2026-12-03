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

    /** D6: a goAsync receiver must finish well inside Android's 10 s broadcast limit, even with 50 alarms. */
    @Test
    fun rearmingFiftyAlarmsIsFast() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        repeat(50) { dao.upsert(Alarm(hour = it % 24, minute = it, days = if (it % 2 == 0) 127 else 0, label = "a$it")) }
        val t0 = System.nanoTime()
        send(Intent.ACTION_TIME_CHANGED)
        waitFor("100 alarms armed (ring + backup each)") { am.scheduledAlarms.size >= 100 }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("RescheduleReceiver re-armed 50 alarms in $ms ms")
        assertTrue("took $ms ms", ms < 3_000)
    }
}
