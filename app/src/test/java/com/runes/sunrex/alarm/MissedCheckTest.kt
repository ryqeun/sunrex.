package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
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

/** L3 (CORE-43): each branch of the missed check: catch up, wait, report once, and the catch-up ledger. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissedCheckTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val nm get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val trace = mutableListOf<Triple<RingTrace.Kind, Long, Long>>()
    private val now = 1_800_000_000_000L
    private val late = AlarmScheduler.BACKUP_DELAY_MS + 60_000 // LATE_MS

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        prefs.edit().clear().commit()
        DeviceStorage.prefs(context, "ring_log").edit().clear().commit()
        DeviceStorage.prefs(context, "ring_stats").edit().clear().commit()
        DeviceStorage.prefs(context, "unsolved_ring").edit().clear().commit()
        WallClock.source = { now }
        RingTrace.listener = { k, id, at, _ -> trace += Triple(k, id, at) }
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        WallClock.source = System::currentTimeMillis
        RingTrace.listener = null
    }

    /** Lines logged since this test began (the log outlives a test; its tail is 300 lines). */
    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1
    private fun armed(id: Long, at: Long, label: String = "lbl") =
        prefs.edit().putLong("at_$id", at).putString("label_$id", label).putString("sound_$id", "snd").putString("snz_$id", "$id,3,5,1").commit()

    private fun catchUps() = am.scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_CATCH_UP }
        .map { shadowOf(it.operation).savedIntent }

    private fun check(rebooted: Boolean = false, erased: Boolean = false) = MissedCheck(context, rebooted, erased)
    private fun missed() = trace.filter { it.first == RingTrace.Kind.MISSED }.map { it.second to it.third }
    private fun movedClock(realNow: Long) {
        prefs.edit().putLong(AlarmScheduler.ARMED_ELAPSED, SystemClock.elapsedRealtime()).putLong(AlarmScheduler.ARMED_AT, realNow).commit()
    }

    @Test
    fun aDueRingNotStartedRingsNowOnItsOwnSlotWithEverythingItNeeds() {
        armed(1, now) // due this very moment
        check().run("app start")
        val i = catchUps().single()
        assertEquals(1L, i.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(now, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        assertEquals("lbl", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals("snd", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(1, 3, 5, 1), Snooze.from(i))
        assertEquals(now, i.getLongExtra(AlarmScheduler.EXTRA_COUNT_FROM, 0))
        assertEquals(now + AlarmScheduler.CATCH_UP_IN_MS, am.scheduledAlarms.single().triggerAtTime)
        assertEquals("$now,$now", prefs.getString("cu_1", null))
        assertEquals(now, prefs.getLong("at_1", 0)) // kept: the original may still get there first
        assertEquals(1, count("due #1 (at "))
        assertEquals(1, count("not ringing yet at a re-arm (app start): ringing it now"))
        assertTrue(missed().isEmpty())
    }

    @Test
    fun noCauseIsCalledAReArm() {
        armed(2, now - 1)
        check().run(null)
        assertEquals(1, count("not ringing yet at a re-arm (re-arm): ringing it now"))
    }

    @Test
    fun aRingStillAheadIsLeftAlone() {
        armed(3, now + 1)
        check().run("app start")
        assertTrue(catchUps().isEmpty())
        assertEquals(now + 1, prefs.getLong("at_3", 0))
        assertTrue(missed().isEmpty())
    }

    @Test
    fun aRingPastItsBackupIsReportedOnceAndDropped() {
        armed(4, now - late) // exactly at the limit: too late to call it on time
        check(erased = true).run("app start")
        assertTrue(catchUps().isEmpty())
        assertEquals(listOf(4L to now - late), missed())
        assertFalse(prefs.contains("at_4"))
        assertTrue(RingLog.isDone(context, 4, now - late))
        assertEquals(1, count("MISSED #4 at "))
        assertEquals(1, count(": " + context.getString(com.runes.sunrex.R.string.why_killed)))
        assertEquals(1, RingStats.totals(context)[RingStats.Kind.MISSED.ordinal])
        assertTrue(nm.allNotifications.isNotEmpty())
        check().run("app start") // nothing left to report
        assertEquals(1, missed().size)
    }

    @Test
    fun aRingThatStartedIsNotReported() {
        armed(5, now - 3 * late)
        RingLog.markStarted(context, 5, now - 3 * late)
        check().run("app start")
        assertTrue(missed().isEmpty())
        assertTrue(catchUps().isEmpty())
        assertTrue(prefs.contains("at_5")) // started, not done: kept until the ring ends
    }

    @Test
    fun aDoneRingDropsItsSavedTimeOnlyOnceDue() {
        armed(6, now)
        RingLog.markDone(context, 6, now)
        armed(7, now + 60_000)
        RingLog.markDone(context, 7, now + 60_000) // the clock was moved back before a solved time
        check().run("app start")
        assertFalse(prefs.contains("at_6"))
        assertTrue(prefs.contains("at_7"))
        assertTrue(missed().isEmpty())
        assertTrue(catchUps().isEmpty())
    }

    @Test
    fun aRingWaitingInLineIsNotReported() {
        val at = now - 3 * late
        armed(8, at)
        UnsolvedRing.saveQueue(context, listOf(Intent().putExtra(AlarmScheduler.EXTRA_ID, 8L).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)))
        assertTrue(check().handled(8, at))
        check().run("app start")
        assertTrue(missed().isEmpty())
    }

    @Test
    fun theClockMovedPastARingThatIsNotLateByRealTime() {
        val at = now - 2 * 60 * 60_000 // two hours "ago" on the moved clock
        armed(9, at)
        movedClock(realNow = at - 60_000) // by real time it is a minute ahead
        check().run("TIME_SET")
        val i = catchUps().single()
        assertEquals(now, i.getLongExtra(AlarmScheduler.EXTRA_COUNT_FROM, 0)) // its 3 h count from now
        assertEquals(1, count("clock moved past #9 (due "))
        assertEquals(1, count(", TIME_SET): ringing it now"))
        assertTrue(missed().isEmpty())
    }

    @Test
    fun aZoneChangeCountsAsAClockMove() {
        val at = now - 60 * 60_000
        armed(10, at)
        movedClock(realNow = at + late - 1)
        check().run("TIMEZONE_CHANGED")
        assertEquals(1, catchUps().size)
        assertEquals(1, count(", TIMEZONE_CHANGED): ringing it now"))
    }

    @Test
    fun aClockMovedPastARingLateByRealTimeTooIsReported() {
        val at = now - 60 * 60_000
        armed(11, at)
        movedClock(realNow = at + late)
        check().run("TIME_SET")
        assertTrue(catchUps().isEmpty())
        assertEquals(listOf(11L to at), missed())
        assertEquals(1, count(": " + context.getString(com.runes.sunrex.R.string.why_clock)))
    }

    @Test
    fun afterARebootOrWithoutAnArmingStampItIsNotAClockMove() {
        val at = now - 60 * 60_000
        armed(12, at)
        movedClock(realNow = at)
        check(rebooted = true).run("TIME_SET")
        assertEquals(listOf(12L to at), missed())
        assertEquals(1, count(": " + context.getString(com.runes.sunrex.R.string.why_rebooted)))

        armed(13, at)
        prefs.edit().remove(AlarmScheduler.ARMED_ELAPSED).putLong(AlarmScheduler.ARMED_AT, at).commit()
        check().run("TIME_SET")
        assertEquals(listOf(12L to at, 13L to at), missed())
        assertTrue(catchUps().isEmpty())

        armed(14, at)
        movedClock(realNow = at)
        check().run("BOOT_COMPLETED") // not a clock cause
        assertEquals(3, missed().size)
        assertEquals(1, count(": " + context.getString(com.runes.sunrex.R.string.why_unknown)))
    }

    @Test
    fun aCatchUpOnItsWayIsNotReportedButOneThatNeverRangIs() {
        prefs.edit().putString("cu_15", "${now - 10 * late},${now - late + 1}").commit() // armed just now
        check().run("app start")
        assertTrue(missed().isEmpty())
        assertTrue(prefs.contains("cu_15"))

        prefs.edit().putString("cu_15", "${now - 10 * late},${now - late}").commit() // armed too long ago
        check().run("app start")
        assertEquals(listOf(15L to now - 10 * late), missed())
        assertEquals(1, count(" (catch-up never rang): "))
        assertFalse(prefs.contains("cu_15"))
    }

    @Test
    fun everyTimeOfAMergedCatchUpIsReportedAndAHandledOneIsNot() {
        val a = now - 20 * late
        val b = now - 10 * late
        val c = now - 5 * late
        RingLog.markDone(context, 17, b)
        prefs.edit().putString("cu_17", "$a;$b;$c,${now - 2 * late}").commit()
        check().run("app start")
        assertEquals(listOf(17L to a, 17L to c), missed())
        assertFalse(prefs.contains("cu_17"))
    }

    @Test
    fun aCatchUpWithNothingOwedOrABadKeyIsDroppedSilently() {
        RingLog.markStarted(context, 18, now - late)
        prefs.edit().putString("cu_18", "${now - late},${now - 9 * late}").putString("cu_x", "1,2").commit()
        check().run("app start")
        assertTrue(missed().isEmpty())
        assertFalse(prefs.contains("cu_18"))
        assertFalse(prefs.contains("cu_x"))
    }

    @Test
    fun anOldSingleTimeLedgerEntryIsReadToo() {
        prefs.edit().putString("cu_19", "${now - 9 * late},${now - 5 * late}").commit()
        check().run(null)
        assertEquals(listOf(19L to now - 9 * late), missed())
    }

    @Test
    fun twoJumpsPastTheSameAlarmShareOneCatchUpThatCoversBoth() {
        val first = now - 2 * 86_400_000L
        val second = now - 86_400_000L
        check().catchUp(20, first, "TIME_SET", countFrom = now)
        check().catchUp(20, second, "TIME_SET", countFrom = now)
        assertEquals("$first;$second,$now", prefs.getString("cu_20", null))
        check().catchUp(20, second, "TIME_SET", countFrom = now) // the same time again: listed once
        assertEquals("$first;$second,$now", prefs.getString("cu_20", null))

        MissedCheck.catchUpRang(context, 20, now) // not one of its times: nothing changes
        assertTrue(prefs.contains("cu_20"))
        MissedCheck.catchUpRang(context, 20, second)
        assertEquals(listOf(Triple(RingTrace.Kind.RANG, 20L, first)), trace)
        assertTrue(RingLog.isDone(context, 20, first))
        assertFalse(RingLog.isDone(context, 20, second)) // its own ring decides that
        assertEquals(1, count("ring #20 also covers its time "))
        assertFalse(prefs.contains("cu_20"))
    }

    @Test
    fun aRingCoveringOnlyItsOwnTimeLeavesNoTrace() {
        check().catchUp(21, now - late, "app start")
        MissedCheck.catchUpRang(context, 21, now - late)
        assertTrue(trace.isEmpty())
        assertFalse(prefs.contains("cu_21"))
        assertEquals(0, count("ring #21 also covers"))
    }

    @Test
    fun aTimeReportedElsewhereLeavesTheLedgerAndItsSavedTime() {
        prefs.edit().putLong("at_22", now - late).putString("cu_22", "${now - 3 * late};${now - late},${now - late}").commit()
        MissedCheck.reportedElsewhere(context, 22, now - late)
        assertFalse(prefs.contains("at_22"))
        assertEquals("${now - 3 * late},${now - late}", prefs.getString("cu_22", null))
        MissedCheck.reportedElsewhere(context, 22, now - 3 * late)
        assertFalse(prefs.contains("cu_22"))

        prefs.edit().putLong("at_23", now + late).putString("cu_23", "${now - late},${now - late}").commit()
        MissedCheck.reportedElsewhere(context, 23, now - 9 * late) // another time: both kept
        assertEquals(now + late, prefs.getLong("at_23", 0))
        assertEquals("${now - late},${now - late}", prefs.getString("cu_23", null))
    }

    @Test
    fun aDueTimeAboutToBeReplacedRingsFirst() {
        armed(24, now - 1)
        MissedCheck.keepDueTime(context, 24)
        val i = catchUps().single()
        assertEquals(now - 1, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        assertEquals(now, i.getLongExtra(AlarmScheduler.EXTRA_COUNT_FROM, 0))
        assertEquals(1, count("not ringing yet at a re-arm (next time armed before it rang): ringing it now"))
        MissedCheck.keepDueTime(context, 24) // already in the ledger: not armed twice
        assertEquals(1, count("(next time armed before it rang)"))
    }

    @Test
    fun keepDueTimeLeavesFutureMissingAndHandledTimesAlone() {
        armed(25, now + 1)
        MissedCheck.keepDueTime(context, 25)
        MissedCheck.keepDueTime(context, 26) // nothing saved
        armed(27, now)
        RingLog.markStarted(context, 27, now)
        MissedCheck.keepDueTime(context, 27)
        armed(28, now)
        RingLog.markDone(context, 28, now)
        MissedCheck.keepDueTime(context, 28)
        assertTrue(catchUps().isEmpty())
        assertNull(prefs.getString("cu_25", null))
        assertEquals(now, prefs.getLong("at_27", 0)) // never removed here
    }
}

/** A refused exact alarm while catching up is logged, not thrown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [RefusingAlarmManager::class])
class MissedCheckRefusedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aRefusedCatchUpIsLoggedAndNotRecorded() {
        val prefs = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
        prefs.edit().clear().commit()
        val line = "FAILED to ring #29 after the clock moved: java.lang.SecurityException: refused"
        val mark = "test start " + java.util.UUID.randomUUID()
        EventLog.addNow(context, mark)
        MissedCheck(context, rebooted = false, erased = false).catchUp(29, System.currentTimeMillis(), "TIME_SET")
        assertEquals(1, EventLog.read(context).substringAfter(mark, "").split(line).size - 1)
        assertFalse(prefs.contains("cu_29"))
    }
}
