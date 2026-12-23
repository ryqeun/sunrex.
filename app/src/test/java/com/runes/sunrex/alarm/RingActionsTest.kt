package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** L3: what each ring-screen button does (snooze, solve, "I'm up"), every effect checked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingActionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val app get() = shadowOf(context as android.app.Application)
    private val prefs get() = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val trace = mutableListOf<Pair<RingTrace.Kind, Long>>()
    private val due = 1_800_000_000_000L

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        prefs.edit().clear().commit()
        RingState.alarmId = 7
        RingState.dueAt = due
        RingState.snooze = Snooze(7, 3, 10, 1)
        RingState.sound = "s"
        RingState.queued = 0
        RingState.dismissing = false
        RingState.ringing.value = false
        RingTrace.listener = { k, id, _, _ -> trace += k to id }
        nm.notify(AlarmReceiver.FALLBACK_ID, Notification())
        nm.notify(AlarmReceiver.WAKE_ID_NOTIFICATION, Notification())
        while (app.nextStartedService != null) Unit
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        RingTrace.listener = null
        RingState.ringing.value = false
        RingState.queued = 0
    }

    /** Lines logged since this test began (the log outlives a test; its tail is 300 lines). */
    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1
    private fun shown(id: Int) = shadowOf(nm).getNotification(id) != null
    private fun stopSent() = app.nextStartedService?.action == RingService.ACTION_STOP

    @Test
    fun snoozeArmsTheSnoozeMarksTheRingDoneAndStopsIt() {
        RingState.ringing.value = true
        val before = count("snooze sum solved")
        RingActions.snoozed(context, "work")
        assertEquals(before + 1, count("snooze sum solved"))
        assertEquals(listOf(RingTrace.Kind.SNOOZED to 7L), trace)
        assertTrue(RingState.dismissing)
        val at = prefs.getLong("at_${AlarmScheduler.snoozeId(7)}", 0)
        assertTrue(at > 0)
        assertEquals("7,3,10,2", prefs.getString("snz_${AlarmScheduler.snoozeId(7)}", null)) // one more snooze used
        assertEquals("work", prefs.getString("label_${AlarmScheduler.snoozeId(7)}", null))
        assertEquals("s", prefs.getString("sound_${AlarmScheduler.snoozeId(7)}", null))
        assertTrue(RingLog.isDone(context, 7, due))
        assertFalse(shown(AlarmReceiver.FALLBACK_ID))
        assertTrue(stopSent())
    }

    @Test
    fun snoozeWithNothingRingingSendsNoStop() {
        RingActions.snoozed(context, "")
        assertNull(app.nextStartedService)
        assertTrue(RingLog.isDone(context, 7, due))
    }

    @Test
    fun aTestAsksNothingAfterwardsButGivesBackACheckItReplaced() {
        val s = AlarmScheduler(context)
        RingState.alarmId = AlarmScheduler.TEST_ID
        RingState.snooze = Snooze.NONE
        s.ringReplacesWakeCheck(AlarmScheduler.TEST_ID)
        RingActions.solved(context)
        assertFalse("a test alone asks nothing", prefs.contains("wake_check_at"))

        s.scheduleWakeCheck() // a real alarm was just solved
        s.ringReplacesWakeCheck(AlarmScheduler.TEST_ID)
        assertFalse("not during the test", prefs.contains("wake_check_at"))
        s.ringReplacesWakeCheck(AlarmScheduler.TEST_ID) // the test's ring restarted after a kill
        RingActions.solved(context)
        assertTrue("the real alarm's check is back", prefs.contains("wake_check_at"))
        assertFalse("given back once", s.takeOwedCheck())

        s.scheduleWakeRing() // "Still up?" was on screen
        s.ringReplacesWakeCheck(AlarmScheduler.TEST_ID)
        s.ringReplacesWakeCheck(7) // a real ring has a check of its own
        assertFalse(s.takeOwedCheck())
    }

    @Test
    fun solvedWithAQueuedAlarmStopsThisRingAndKeepsTheScreen() {
        RingState.queued = 1
        val before = count("mission solved")
        assertTrue(RingActions.solved(context))
        assertEquals(before + 1, count("mission solved"))
        assertEquals(listOf(RingTrace.Kind.SOLVED to 7L), trace)
        assertTrue(RingState.dismissing)
        assertTrue(RingLog.isDone(context, 7, due))
        assertFalse(shown(AlarmReceiver.FALLBACK_ID))
        assertTrue(stopSent()) // sent even if the flag says not ringing: the next alarm in line needs it
        assertEquals(0, prefs.getLong("wake_check_at", 0)) // no wake check while another alarm waits
    }

    @Test
    fun solvedLastRingStopsItAndArmsTheWakeCheck() {
        RingState.ringing.value = true
        assertFalse(RingActions.solved(context))
        assertTrue(stopSent())
        assertTrue(prefs.getLong("wake_check_at", 0) > 0)
        assertTrue(am.scheduledAlarms.isNotEmpty())
        assertTrue(RingLog.isDone(context, 7, due))
    }

    @Test
    fun solvedWithNothingRingingStillArmsTheWakeCheck() {
        assertFalse(RingActions.solved(context))
        assertNull(app.nextStartedService)
        assertTrue(prefs.getLong("wake_check_at", 0) > 0)
    }

    @Test
    fun imUpCancelsTheCheckAndItsNotice() {
        AlarmScheduler(context).scheduleWakeCheck()
        val before = count("user confirmed awake")
        RingActions.confirmedAwake(context)
        assertEquals(before + 1, count("user confirmed awake"))
        assertEquals(0, prefs.getLong("wake_check_at", 0))
        assertFalse(shown(AlarmReceiver.WAKE_ID_NOTIFICATION))
        assertTrue(shown(AlarmReceiver.FALLBACK_ID)) // only the wake notice goes
    }
}
