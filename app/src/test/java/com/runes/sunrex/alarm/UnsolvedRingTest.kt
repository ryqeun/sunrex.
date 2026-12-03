package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** H2: a ring cut off by a reboot or force-stop rings again on the next boot or app start, within 3 h of its time. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnsolvedRingTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After fun reset() {
        RingState.ringing.value = false
        RingState.dismissing = false
    }

    private fun ring(id: Long, at: Long) = Intent(context, RingService::class.java).putExtra(AlarmScheduler.EXTRA_ID, id)
        .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, "work")

    @Test
    fun cutOffRingResumesWithItsDetails() {
        val at = System.currentTimeMillis() - 40 * 60_000
        UnsolvedRing.save(context, ring(3, at).also { Snooze(3, 2, 5, 1).putInto(it) })
        assertTrue(UnsolvedRing.resume(context, "BOOT_COMPLETED"))
        val alarm = shadowOf(context.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.single()
        assertTrue(alarm.triggerAtMs - System.currentTimeMillis() in 0..5_000L) // rings within seconds, via the alarm path
        val i = shadowOf(alarm.operation).savedIntent
        assertEquals(AlarmReceiver.ACTION_RESUME, i.action)
        assertEquals(3L, i.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(at, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        assertEquals("work", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals(Snooze(3, 2, 5, 1), Snooze.from(i))
    }

    @Test
    fun notResumedWhenTooLateOrAlreadyRinging() {
        UnsolvedRing.save(context, ring(4, System.currentTimeMillis() - 4 * 60 * 60_000))
        assertFalse(UnsolvedRing.resume(context, "app start"))
        assertFalse(UnsolvedRing.resume(context, "app start")) // cleared: not tried again
        UnsolvedRing.save(context, ring(5, System.currentTimeMillis()))
        RingState.ringing.value = true
        assertFalse(UnsolvedRing.resume(context, "TIME_SET"))
        assertTrue(shadowOf(context.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.isEmpty())
    }

    @Test
    fun solvedRingIsForgottenKilledRingIsKept() {
        val now = System.currentTimeMillis()
        val solved = Robolectric.buildService(RingService::class.java, ring(6, now)).create().startCommand(0, 1)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        RingState.dismissing = true
        solved.destroy()
        RingState.ringing.value = false
        assertFalse(UnsolvedRing.resume(context, "app start"))

        val killed = Robolectric.buildService(RingService::class.java, ring(7, now)).create().startCommand(0, 1)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        RingState.dismissing = false
        killed.destroy() // like a force-stop: the record stays
        RingState.ringing.value = false
        assertTrue(UnsolvedRing.resume(context, "app start"))
    }
}
