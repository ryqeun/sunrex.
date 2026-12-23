package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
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

/** L3 (CORE-43): the saved ring and its line (A4 / L1), edge by edge: what resumes, what is reported, what is kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnsolvedRingLineTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val ur get() = DeviceStorage.prefs(context, "unsolved_ring")
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val trace = mutableListOf<Pair<RingTrace.Kind, Long>>()
    private val now = 1_800_000_000_000L
    private val max = LongRing.MAX_AFTER_ALARM_MS

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        ur.edit().clear().commit()
        DeviceStorage.prefs(context, "ring_log").edit().clear().commit()
        DeviceStorage.prefs(context, "ring_stats").edit().clear().commit()
        DeviceStorage.prefs(context, AlarmScheduler.PREFS).edit().clear().commit()
        WallClock.source = { now }
        RingTrace.listener = { k, id, _, _ -> trace += k to id }
        RingState.ringing.value = false
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        WallClock.source = System::currentTimeMillis
        RingTrace.listener = null
    }

    /** Lines logged since this test began (the log outlives a test; its tail is 300 lines). */
    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1
    private fun ring(id: Long, at: Long, label: String = "L$id") = Intent().putExtra(AlarmScheduler.EXTRA_ID, id)
        .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label)
    private fun ids(q: Collection<Intent>) = q.map { it.getLongExtra(AlarmScheduler.EXTRA_ID, 0) }
    private fun resumed() = am.scheduledAlarms.map { shadowOf(it.operation).savedIntent }.filter { it.action == AlarmReceiver.ACTION_RESUME }

    @Test
    fun theLineKeepsEachAlarmsDetails() {
        val a = ring(1, now - 60_000, "tab\there").putExtra(AlarmScheduler.EXTRA_SOUND, "snd").also { Snooze(1, 3, 7, 2).putInto(it) }
        UnsolvedRing.saveQueue(context, listOf(a, ring(2, now - 30_000, "two\nlines")))
        val back = UnsolvedRing.restoreQueue(context, ring(9, now))
        assertEquals(listOf(1L, 2L), ids(back))
        assertEquals("snd", back[0].getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(1, 3, 7, 2), Snooze.from(back[0]))
        assertEquals("tab\there", back[0].getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals("two lines", back[1].getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertNull(back[1].getStringExtra(AlarmScheduler.EXTRA_SOUND))
        UnsolvedRing.saveQueue(context, emptyList())
        assertFalse(ur.contains("queue"))
    }

    @Test
    fun aDamagedLineIsSkippedNotFatal() {
        ur.edit().putString("queue", "x\t1\t1;0;5;0\t\tbad id\n3\ty\t3;0;5;0\t\tbad time\nshort\n4\t${now - 1}\t4;0;5;0\t\tok").commit()
        assertEquals(listOf(4L), ids(UnsolvedRing.restoreQueue(context, ring(9, now))))
        assertTrue(UnsolvedRing.isWaiting(context, 4, now - 1))
        assertFalse(UnsolvedRing.isWaiting(context, 3, 0))
    }

    @Test
    fun exactlyThreeHoursLateLeavesTheLine() {
        UnsolvedRing.saveQueue(context, listOf(ring(5, now - max), ring(6, now - max + 1)))
        assertEquals(listOf(6L), ids(UnsolvedRing.restoreQueue(context, ring(9, now))))
    }

    @Test
    fun theStartingRingAndDoneOnesAreNotQueuedAgain() {
        UnsolvedRing.save(context, ring(7, now - 1_000))
        UnsolvedRing.saveQueue(context, listOf(ring(8, now - 500), ring(7, now - 1_000), ring(10, now - 100)))
        RingLog.markDone(context, 10, now - 100)
        assertEquals(listOf(7L, 8L), ids(UnsolvedRing.restoreQueue(context, ring(11, now))))
        assertEquals(listOf(8L), ids(UnsolvedRing.restoreQueue(context, ring(7, now - 1_000))))
    }

    @Test
    fun theSavedRingIsWaitingAndSoIsEachLine() {
        UnsolvedRing.save(context, ring(12, now - 5))
        UnsolvedRing.saveQueue(context, listOf(ring(13, now - 4)))
        assertTrue(UnsolvedRing.isWaiting(context, 12, now - 5))
        assertTrue(UnsolvedRing.isWaiting(context, 13, now - 4))
        assertFalse(UnsolvedRing.isWaiting(context, 13, now - 5))
        assertFalse(UnsolvedRing.isWaiting(context, 14, now - 4))
        UnsolvedRing.clear(context)
        assertFalse(UnsolvedRing.isWaiting(context, 12, now - 5))
    }

    @Test
    fun nextOwedSkipsDoneAlarmsWithANote() {
        RingLog.markDone(context, 15, now - 3)
        val q = ArrayDeque(listOf(ring(15, now - 3), ring(16, now - 2), ring(17, now - 1)))
        assertEquals(16L, UnsolvedRing.nextOwed(context, q)?.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(1, count("alarm #15 in line was already solved or reported missed: skipped"))
        assertEquals(listOf(17L), ids(q))
        RingLog.markDone(context, 17, now - 1)
        assertNull(UnsolvedRing.nextOwed(context, q))
        assertTrue(q.isEmpty())
    }

    @Test
    fun restoringReportsTheStaleOnesOnceAndNamesTheRest() {
        DeviceStorage.prefs(context, AlarmScheduler.PREFS).edit().putLong("at_18", now - max).commit()
        UnsolvedRing.saveQueue(context, listOf(ring(18, now - max), ring(19, now - 60_000), ring(20, now - 30_000)))
        val q = ArrayDeque<Intent>()
        UnsolvedRing.restoreInto(context, q, ring(21, now))
        assertEquals(listOf(19L, 20L), ids(q))
        assertEquals(1, count("restored 2 alarm(s) waiting in line: #19, #20"))
        assertEquals(listOf(RingTrace.Kind.MISSED to 18L), trace)
        assertEquals(1, count("MISSED #18 at "))
        assertEquals(1, count(": waited in line behind an unsolved ring for 3 hours"))
        assertTrue(RingLog.isDone(context, 18, now - max))
        assertEquals(1, RingStats.totals(context)[RingStats.Kind.MISSED.ordinal])
        assertFalse(DeviceStorage.prefs(context, AlarmScheduler.PREFS).contains("at_18")) // not reported a second time
        assertEquals(listOf(19L, 20L), ids(UnsolvedRing.restoreQueue(context, ring(21, now)))) // the line was saved again

        val q2 = ArrayDeque<Intent>()
        UnsolvedRing.restoreInto(context, q2, ring(21, now)) // again: no second notice
        assertEquals(1, trace.size)
    }

    @Test
    fun aStaleAlarmThatRangOrWasSolvedGetsNoNotice() {
        RingLog.markStarted(context, 22, now - max)
        RingLog.markDone(context, 23, now - max - 1)
        UnsolvedRing.saveQueue(context, listOf(ring(22, now - max), ring(23, now - max - 1), ring(24, now - max + 1)))
        val q = ArrayDeque<Intent>()
        UnsolvedRing.restoreInto(context, q, ring(25, now))
        assertTrue(trace.isEmpty())
        assertEquals(listOf(24L), ids(q))
    }

    @Test
    fun nothingRestoredSaysNothing() {
        val q = ArrayDeque<Intent>()
        UnsolvedRing.restoreInto(context, q, ring(26, now))
        assertTrue(q.isEmpty())
        assertEquals(0, count("restored "))
    }

    @Test
    fun aClockJumpCatchUpCountsItsThreeHoursFromItsStart() {
        UnsolvedRing.save(context, ring(27, now - 5 * 60 * 60_000).putExtra(AlarmScheduler.EXTRA_COUNT_FROM, now - 60 * 60_000))
        assertEquals(now - 60 * 60_000, ur.getLong("from", 0))
        assertTrue(UnsolvedRing.resume(context, "boot", now))
        assertEquals(now - 60 * 60_000, resumed().single().getLongExtra(AlarmScheduler.EXTRA_COUNT_FROM, 0))
        assertEquals(1, count("RESUMING unsolved ring #27 after boot (60 min after its time)"))
    }

    @Test
    fun aPlainRingCarriesNoCountFrom() {
        UnsolvedRing.save(context, ring(28, now - 60_000))
        assertEquals(0L, ur.getLong("from", -1))
        assertTrue(UnsolvedRing.resume(context, "boot", now))
        assertFalse(resumed().single().hasExtra(AlarmScheduler.EXTRA_COUNT_FROM))
    }

    @Test
    fun exactlyThreeHoursAfterItsStartIsOver() {
        UnsolvedRing.save(context, ring(29, now - 9 * max).putExtra(AlarmScheduler.EXTRA_COUNT_FROM, now - max))
        assertFalse(UnsolvedRing.resume(context, "boot", now))
        assertEquals(1, count("unsolved ring #29 not resumed after boot: 180 min after its time"))
    }

    @Test
    fun aClockMovedBackRoundsUpTheMinutes() {
        UnsolvedRing.save(context, ring(30, now + 60_001))
        assertTrue(UnsolvedRing.resume(context, "TIME_SET", now))
        assertEquals(1, count("RESUMING unsolved ring #30 after TIME_SET (clock moved back: 2 min before its time)"))
        UnsolvedRing.save(context, ring(31, now + 60_000))
        assertTrue(UnsolvedRing.resume(context, "TIME_SET", now))
        assertEquals(1, count("RESUMING unsolved ring #31 after TIME_SET (clock moved back: 1 min before its time)"))
    }

    @Test
    fun theNextInLineTakesOverAndTheRestStayInLine() {
        UnsolvedRing.save(context, ring(32, now - max))
        UnsolvedRing.saveQueue(context, listOf(ring(33, now - max), ring(34, now - 120_000), ring(35, now - 60_000)))
        assertTrue(UnsolvedRing.resume(context, "app start", now))
        assertEquals(1, count("unsolved ring #32 not resumed after app start: 180 min after its time"))
        assertEquals(1, count("RESUMING unsolved ring #34 after app start (2 min after its time)"))
        assertEquals(34L, resumed().single().getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(listOf(RingTrace.Kind.MISSED to 33L), trace) // waited too long: reported, not resumed
        assertEquals(listOf(35L), ids(UnsolvedRing.restoreQueue(context, ring(34, now - 120_000))))
        assertEquals(34L, ur.getLong("id", 0))
    }

    @Test
    fun aSolvedRingHandsOverToNobodyWhenTheLineIsEmpty() {
        UnsolvedRing.save(context, ring(36, now - 60_000))
        RingLog.markDone(context, 36, now - 60_000)
        assertFalse(UnsolvedRing.resume(context, "app start", now))
        assertEquals(1, count("unsolved ring #36 not resumed after app start: already solved or reported missed"))
        assertFalse(ur.contains("at"))
        assertTrue(resumed().isEmpty())
    }

    @Test
    fun aDoneAlarmInLineDoesNotTakeOver() {
        UnsolvedRing.save(context, ring(37, now - max - 1))
        UnsolvedRing.saveQueue(context, listOf(ring(38, now - 60_000)))
        RingLog.markDone(context, 38, now - 60_000)
        assertFalse(UnsolvedRing.resume(context, "app start", now))
        assertTrue(resumed().isEmpty())
    }

    @Test
    fun whileRingingOnlyACrashResumes() {
        UnsolvedRing.save(context, ring(39, now - 60_000))
        RingState.ringing.value = true
        try {
            assertFalse(UnsolvedRing.resume(context, "app start", now))
            assertTrue(resumed().isEmpty())
            assertTrue(UnsolvedRing.resume(context, "crash", now, evenIfRinging = true))
        } finally {
            RingState.ringing.value = false
        }
    }

    /** L3: a ring restored into a new process keeps its snooze count (the count never resets mid-wake-up). */
    @Test
    fun restoredAndResumedRingsKeepTheirSnoozeCount() {
        val a = ring(30, now - 60_000).also { Snooze(30, 3, 7, 2).putInto(it) }
        UnsolvedRing.saveQueue(context, listOf(a))
        val q = ArrayDeque<Intent>()
        UnsolvedRing.restoreInto(context, q, ring(31, now))
        assertEquals(Snooze(30, 3, 7, 2), Snooze.from(q.single()))

        UnsolvedRing.save(context, ring(32, now - 60_000).also { Snooze(32, 4, 9, 1).putInto(it) })
        assertTrue(UnsolvedRing.resume(context, "test", now))
        assertEquals(Snooze(32, 4, 9, 1), Snooze.from(resumed().single()))
    }

    @Test
    fun restoringSavesTheLineWithoutTheStaleOnes() {
        UnsolvedRing.saveQueue(context, listOf(ring(33, now - max), ring(34, now - 1_000)))
        UnsolvedRing.restoreInto(context, ArrayDeque(), ring(35, now))
        assertFalse(UnsolvedRing.isWaiting(context, 33, now - max))
        assertTrue(UnsolvedRing.isWaiting(context, 34, now - 1_000))
    }

    @Test
    fun aStaleAlarmInLineGetsAMissedNoticeWithItsLabel() {
        val nm = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val before = nm.allNotifications.size
        UnsolvedRing.saveQueue(context, listOf(ring(36, now - max, "Gym")))
        UnsolvedRing.restoreInto(context, ArrayDeque(), ring(37, now))
        val posted = nm.allNotifications.drop(before)
        assertEquals(1, posted.size)
        val text = posted.single().extras.let { "${it.getCharSequence("android.title")} ${it.getCharSequence("android.text")}" }
        assertTrue(text, text.contains("Gym"))
    }

    @Test
    fun exactlyThreeHoursLateInLineIsReportedNotHandedOver() {
        UnsolvedRing.save(context, ring(38, now - max - 1))
        UnsolvedRing.saveQueue(context, listOf(ring(39, now - max)))
        assertFalse(UnsolvedRing.resume(context, "test", now))
        assertEquals(listOf(RingTrace.Kind.MISSED to 39L), trace)
        assertTrue(resumed().isEmpty())
    }

    @Test
    fun aRingHandedOverFromTheLineThatNeverRangIsReportedWhenTooLate() { // L1 seed 4610442
        UnsolvedRing.save(context, ring(41, now - max - 120 * 60_000))
        UnsolvedRing.saveQueue(context, listOf(ring(42, now - 120 * 60_000)))
        assertTrue(UnsolvedRing.resume(context, "zone change", now)) // #42 is next; a force-stop erases its resume
        assertEquals(42L, ur.getLong("id", 0))
        trace.clear()
        assertFalse(UnsolvedRing.resume(context, "app start", now + 60 * 60_000))
        assertEquals(listOf(RingTrace.Kind.MISSED to 42L), trace)
        assertFalse(UnsolvedRing.resume(context, "app start", now + 61 * 60_000)) // once
        assertEquals(listOf(RingTrace.Kind.MISSED to 42L), trace)
    }

    @Test
    fun resumedRightOnItsTimeSaysZeroMinutesAfter() {
        UnsolvedRing.save(context, ring(40, now))
        assertTrue(UnsolvedRing.resume(context, "test", now))
        assertEquals(1, count("RESUMING unsolved ring #40 after test (0 min after its time)"))
    }
}
