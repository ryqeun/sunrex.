package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashLogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val original = Thread.getDefaultUncaughtExceptionHandler()

    @After fun restore() {
        Thread.setDefaultUncaughtExceptionHandler(original)
        RingState.ringing.value = false
        UnsolvedRing.clear(context)
    }

    private fun armed() = shadowOf(context.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms

    private fun crash(e: Throwable) = Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), e)

    @Test
    fun crashMidRingResumesTheRingAndEndsTheProcessInsteadOfAndroidsDialog() { // CORE-33, e2e faults run 47432019937
        val at = System.currentTimeMillis() - 60_000
        UnsolvedRing.save(
            context,
            Intent().putExtra(AlarmScheduler.EXTRA_ID, 8L).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)
                .putExtra(AlarmScheduler.EXTRA_LABEL, "work")
        )
        RingState.ringing.value = true
        var passedOn: Throwable? = null
        var killed = 0
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        CrashLog.install(context) { killed++ }
        crash(IllegalStateException("mission"))

        assertEquals("the process ends itself", 1, killed)
        assertNull("Android's handler (crash dialog, frozen process) is not used mid-ring", passedOn)
        val alarm = armed().single()
        assertTrue(alarm.triggerAtMs - System.currentTimeMillis() in 0..5_000L) // rings again within seconds
        val i = shadowOf(alarm.operation).savedIntent
        assertEquals(AlarmReceiver.ACTION_RESUME, i.action)
        assertEquals(8L, i.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(at, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        val log = EventLog.read(context)
        assertTrue(log, log.contains("RESUMING unsolved ring #8 after a crash mid-ring (1 min after its time)"))
        assertTrue(log, log.contains("IllegalStateException: mission"))
    }

    @Test
    fun crashMidRingWithoutASavedRingStillEndsTheProcess() {
        UnsolvedRing.clear(context)
        RingState.ringing.value = true
        var passedOn: Throwable? = null
        var killed = 0
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        CrashLog.install(context) { killed++ }
        crash(IllegalStateException("x"))

        assertEquals(1, killed)
        assertNull(passedOn)
        assertTrue(armed().isEmpty())
        assertTrue(EventLog.read(context).contains("crash mid-ring: no unsolved ring saved, Android restarts the ring service"))
    }

    @Test
    fun crashWhenNotRingingGoesToAndroidAndNothingIsArmed() {
        UnsolvedRing.save(context, Intent().putExtra(AlarmScheduler.EXTRA_ID, 2L).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, System.currentTimeMillis()))
        var killed = 0
        var passedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        CrashLog.install(context) { killed++ }
        val boom = IllegalStateException("idle")
        crash(boom)

        assertEquals(0, killed)
        assertSame(boom, passedOn)
        assertTrue(armed().isEmpty())
    }

    @Test
    fun crashIsLoggedShownInCopyLogAndPassedOn() {
        DeviceStorage.prefs(context, "crash").edit().clear().commit()
        assertNull(CrashLog.last(context))
        var passedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        CrashLog.install(context)
        val boom = IllegalStateException("boom")
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), boom)

        assertSame("the crash still reaches Android's handler", boom, passedOn)
        val log = EventLog.read(context)
        assertTrue(log, log.contains("Sunrex crashed last time:") && log.contains("IllegalStateException: boom"))
        assertTrue(log, log.contains("CRASH on thread") && log.contains("CrashLogTest"))
    }

    @Test
    fun installedAgainInTheSameProcessRecordsAndPassesOnOnce() { // L5: a new Application per unit test stacked handlers
        var passedOn = 0
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> passedOn++ }
        repeat(3) { CrashLog.install(context) }
        val mark = "test start " + java.util.UUID.randomUUID()
        EventLog.addNow(context, mark)
        crash(IllegalStateException("once"))

        assertEquals(1, passedOn)
        assertEquals(1, EventLog.read(context).substringAfter(mark).split("CRASH on thread").size - 1)
    }
}
