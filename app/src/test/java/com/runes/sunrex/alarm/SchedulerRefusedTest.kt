package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager

/** An AlarmManager that refuses every alarm clock, as Android 12+ does once "Alarms & reminders" is revoked. */
@Implements(AlarmManager::class)
class RefusingAlarmManager : ShadowAlarmManager() {
    @Implementation
    override fun setAlarmClock(info: AlarmManager.AlarmClockInfo, operation: PendingIntent) = throw SecurityException("refused")
}

/** CORE-43: a refused exact alarm is logged, never recorded as armed, and never crashes the caller. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [RefusingAlarmManager::class])
class SchedulerRefusedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")

    private fun count(line: String) = EventLog.read(context).split(line).size - 1

    @Test
    fun refusedExactAlarmIsLoggedAndNothingIsRecorded() {
        prefs.edit().clear().commit()
        val scheduler = AlarmScheduler(context)
        val ring = "FAILED to schedule #51: java.lang.SecurityException: refused"
        val check = "FAILED to schedule wake check: java.lang.SecurityException: refused"
        val before = count(ring) to count(check)
        scheduler.schedule(Alarm(id = 51L, hour = 7, minute = 0, days = 127))
        scheduler.scheduleWakeCheck()
        assertEquals(before.first + 1 to before.second + 1, count(ring) to count(check))
        assertFalse("not recorded as armed", prefs.contains("at_51"))
        assertFalse("no boot stamp for an alarm that isn't armed", prefs.contains("boot_count"))
    }
}
