package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A holiday may never do more than it says: only repeating alarms, only until its end, and never for good. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HolidayTest {
    private val now = ZonedDateTime.parse("2027-01-04T22:00:00+06:00[Asia/Dhaka]") // a Monday
    private val daily = Alarm(id = 1, hour = 7, minute = 0, days = 0b1111111)

    private fun until(days: Int) = Holiday.until(days, now.zone, now.toLocalDate())

    private fun next(a: Alarm, at: ZonedDateTime = now) =
        java.time.Instant.ofEpochMilli(AlarmScheduler.nextRing(a, at)).atZone(now.zone).toLocalDateTime().toString()

    @Test
    fun aRepeatingAlarmComesBackByItself() {
        assertEquals("2027-01-07T07:00", next(daily.copy(pauseUntil = until(3))))
        assertEquals("2027-01-11T07:00", next(daily.copy(days = 1, pauseUntil = until(7)))) // Mondays only
        assertEquals("2027-01-07T00:00", next(daily.copy(hour = 0, pauseUntil = until(3)))) // the very first minute counts
        assertEquals("2027-01-08T07:00", next(daily.copy(pauseUntil = until(3)), now.plusDays(3))) // over: like any other day
    }

    @Test
    fun aOneTimeAlarmRingsAnyway() = assertEquals("2027-01-05T07:00", next(daily.copy(days = 0, pauseUntil = until(14))))

    @Test
    fun aDamagedOrFarOffEndIsIgnored() {
        for (bad in listOf(Long.MAX_VALUE, until(400), -5L, 1L)) assertEquals("2027-01-05T07:00", next(daily.copy(pauseUntil = bad)))
        assertFalse(Holiday.isOn(0, 0))
        assertEquals(0L, Holiday.current(listOf(daily.copy(enabled = false, pauseUntil = until(3))), now.toInstant().toEpochMilli()))
    }

    @Test
    fun thePhoneIsArmedForTheDayAfter() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val a = daily.copy(pauseUntil = Holiday.until(7))
        AlarmScheduler(app).schedule(a)
        val first = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.minOf { it.triggerAtMs }
        assertEquals(AlarmScheduler.nextRing(a), first)
        assert(first >= a.pauseUntil)
    }
}
