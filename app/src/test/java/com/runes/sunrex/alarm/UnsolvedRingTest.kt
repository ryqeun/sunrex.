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

    private fun armed() = shadowOf(context.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms

    // CORE-43: EventLog is process-wide and outlives each test (pitest re-runs a test many times in one JVM), so a
    // plain "log contains" passed on a line from an earlier run: count the line before and after [action] instead.
    private fun count(text: String) = EventLog.read(context).split(text).size - 1
    private fun <T> logsOnce(text: String, action: () -> T): T {
        val before = count(text)
        val result = action()
        assertTrue(text, (1..50).any { count(text) == before + 1 || false.also { Thread.sleep(20) } })
        return result
    }

    @Test
    fun resumeWindowEdgesSoundAndLog() { // CORE-20: mutants that survived at the 0 / 3 h edges and in the log
        val now = System.currentTimeMillis()
        // L1: alarm time in the future (the clock moved back mid-ring): the ring was going on, so it resumes
        UnsolvedRing.save(context, ring(8, now + 60_000))
        assertTrue(logsOnce("RESUMING unsolved ring #8 after TIME_SET (clock moved back: 1 min before its time)") { UnsolvedRing.resume(context, "TIME_SET") })
        UnsolvedRing.clear(context)
        armed().forEach { it.operation?.let(context.getSystemService(android.app.AlarmManager::class.java)::cancel) }

        UnsolvedRing.save(context, ring(9, now - LongRing.MAX_AFTER_ALARM_MS + 60_000).putExtra(AlarmScheduler.EXTRA_SOUND, "builtin:siren"))
        // a minute inside the 3 h window
        assertTrue(logsOnce("RESUMING unsolved ring #9 after boot (179 min after its time)") { UnsolvedRing.resume(context, "boot") })
        val alarm = armed().single()
        assertTrue(alarm.triggerAtMs - now in 1_000L..5_000L) // ~1.5 s out, never "now"
        assertEquals("builtin:siren", shadowOf(alarm.operation).savedIntent.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        UnsolvedRing.clear(context)

        UnsolvedRing.save(context, ring(10, System.currentTimeMillis() - LongRing.MAX_AFTER_ALARM_MS - 1_000))
        // just past 3 h
        assertFalse(logsOnce("unsolved ring #10 not resumed after boot: 180 min after its time") { UnsolvedRing.resume(context, "boot") })
        assertFalse(DeviceStorage.prefs(context, "unsolved_ring").contains("at")) // forgotten, not kept for later
    }

    @Test
    fun resumeWindowToTheMillisecond() { // CORE-29: `now` injected, so the 0 and 3 h edges are exact
        val at = 1_800_000_000_000L
        fun resumesAt(now: Long): Boolean {
            UnsolvedRing.save(context, ring(11, at))
            return UnsolvedRing.resume(context, "boot", now).also { UnsolvedRing.clear(context) }
        }
        assertTrue("at the alarm instant", resumesAt(at))
        assertTrue("1 ms before the alarm time (clock moved back mid-ring, L1)", resumesAt(at - 1))
        assertTrue("1 ms inside 3 h", resumesAt(at + LongRing.MAX_AFTER_ALARM_MS - 1))
        assertFalse("exactly 3 h after", resumesAt(at + LongRing.MAX_AFTER_ALARM_MS))
        UnsolvedRing.save(context, ring(12, at))
        val resumed = logsOnce("RESUMING unsolved ring #12 after boot (125 min after its time)") {
            UnsolvedRing.resume(context, "boot", at + 125 * 60_000 + 59_999)
        }
        assertTrue(resumed)
        UnsolvedRing.clear(context)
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
