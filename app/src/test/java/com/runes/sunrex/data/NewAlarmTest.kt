package com.runes.sunrex.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a new alarm starts with. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewAlarmTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = context.getSharedPreferences("new_alarm", Context.MODE_PRIVATE)

    @Before fun clean() {
        prefs.edit().clear().commit()
    }

    @Test
    fun startsPlain() {
        assertEquals(Alarm(hour = 7, minute = 0), NewAlarm.of(context))
        assertEquals(Alarm(hour = 5, minute = 45), NewAlarm.of(context, 5, 45))
    }

    @Test
    fun remembersTheChoicesButNeverTheTimeDaysOrLabel() {
        val chosen = Alarm(
            hour = 7,
            minute = 0,
            sound = "builtin:siren",
            snoozeCount = 2,
            snoozeMinutes = 10,
            mission = "shake",
            level = 2,
            stillUp = false,
            vibrate = false,
            gentle = true
        )
        NewAlarm.save(context, chosen.copy(id = 9, hour = 3, minute = 33, days = 127, label = "old", skipAt = 5, pauseUntil = 6))
        assertEquals(chosen, NewAlarm.of(context))
    }

    @Test
    fun damagedSettingsStillGiveAnAlarm() {
        prefs.edit().putInt("snoozes", 99).putInt("level", -4).commit()
        assertEquals(Alarm(hour = 7, minute = 0, snoozeCount = 3, level = 0), NewAlarm.of(context))
        prefs.edit().putString("level", "loud").commit() // the wrong type
        assertEquals(Alarm(hour = 7, minute = 0), NewAlarm.of(context))
    }
}
