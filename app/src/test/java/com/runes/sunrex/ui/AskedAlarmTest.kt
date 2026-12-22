package com.runes.sunrex.ui

import android.content.Intent
import android.provider.AlarmClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Other apps can ask for an alarm: the editor gets clean values whatever they send. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AskedAlarmTest {
    private fun ask() = Intent(AlarmClock.ACTION_SET_ALARM)

    @Test
    fun aSpokenAlarmFillsTheEditor() {
        val a = askedAlarm(
            ask().putExtra(AlarmClock.EXTRA_HOUR, 6).putExtra(AlarmClock.EXTRA_MINUTES, 45).putExtra(AlarmClock.EXTRA_MESSAGE, "Gym")
                .putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, arrayListOf(1, 2, 7)) // Sunday, Monday, Saturday
        )!!
        assertEquals(listOf(6, 45, 0b1100001), listOf(a.hour, a.minute, a.days))
        assertEquals("Gym", a.label)
        assertEquals(0L, a.id)
    }

    @Test
    fun nonsenseBecomesAPlainNewAlarm() {
        val a = askedAlarm(
            ask().putExtra(AlarmClock.EXTRA_HOUR, 99).putExtra(AlarmClock.EXTRA_MINUTES, -3).putExtra(AlarmClock.EXTRA_MESSAGE, "x\n".repeat(500))
                .putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, arrayListOf(0, 8, -1, Int.MAX_VALUE))
        )!!
        assertEquals(listOf(7, 0, 0), listOf(a.hour, a.minute, a.days))
        assertEquals("x".repeat(40), a.label)
        assertEquals(7, askedAlarm(ask().putExtra(AlarmClock.EXTRA_HOUR, "seven"))!!.hour)
    }

    @Test
    fun anOrdinaryStartAsksForNothing() {
        assertNull(askedAlarm(null))
        assertNull(askedAlarm(Intent(Intent.ACTION_MAIN)))
    }
}
