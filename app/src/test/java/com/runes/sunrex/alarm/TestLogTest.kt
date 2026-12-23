package com.runes.sunrex.alarm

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
import org.robolectric.annotation.Config

/** What the test screen says about the last test alarms. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TestLogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = DeviceStorage.prefs(context, "test_ring")
    private val at = 1_800_000_000_000L

    @Before fun clean() {
        prefs.edit().clear().commit()
        RingState.ringing.value = false
    }

    @After fun quiet() {
        RingState.ringing.value = false
        RingState.alarmId = 0
    }

    @Test
    fun onTimeWithItsScreenPasses() {
        TestLog.armed(context, at)
        TestLog.passed(context, at, at + 800, shown = true)
        val r = TestLog.read(context, at + 10 * 60_000).single()
        assertEquals(TestLog.Result(at, 800, true), r)
        assertTrue(r.rang && r.onTime && r.passed)
    }

    @Test
    fun lateOrHiddenFails() {
        TestLog.passed(context, at, at + 12_000, shown = true)
        TestLog.passed(context, at + 100_000, at + 100_500, shown = false)
        val (hidden, late) = TestLog.read(context, at + 200_000)
        assertTrue(late.rang && !late.onTime && !late.passed)
        assertTrue(hidden.onTime && !hidden.passed)
    }

    @Test
    fun aRingWithoutItsTimeCountsFromTheArmedOne() {
        TestLog.armed(context, at)
        TestLog.passed(context, 0, at + 2_000, shown = true)
        assertEquals(TestLog.Result(at, 2_000, true), TestLog.read(context, at + 3_000).single())
    }

    @Test
    fun silenceFailsOnlyOnceTheBackupRingIsOverdue() {
        TestLog.armed(context, at)
        assertTrue(TestLog.read(context, at + TestLog.GIVE_UP_MS).isEmpty())
        val r = TestLog.read(context, at + TestLog.GIVE_UP_MS + 1).single()
        assertFalse(r.rang || r.onTime || r.passed)
        assertEquals(1, TestLog.read(context, at + 2 * TestLog.GIVE_UP_MS).size) // counted once
    }

    @Test
    fun aTestStillRingingHasNotFailed() {
        TestLog.armed(context, at)
        RingState.ringing.value = true
        RingState.alarmId = AlarmScheduler.TEST_ID
        assertTrue(TestLog.read(context, at + 10 * TestLog.GIVE_UP_MS).isEmpty())
    }

    @Test
    fun aCancelledTestLeavesNothing() {
        TestLog.armed(context, at)
        TestLog.cancelled(context)
        assertTrue(TestLog.read(context, at + 2 * TestLog.GIVE_UP_MS).isEmpty())
    }

    @Test
    fun onlyTheUserKnowsIfItWasHeard() {
        TestLog.heard(context, true) // nothing to answer about yet
        assertTrue(TestLog.read(context, at).isEmpty())
        TestLog.passed(context, at - 60_000, at - 60_000, shown = true)
        TestLog.passed(context, at, at, shown = true)
        assertNull(TestLog.read(context, at)[0].heard)
        TestLog.heard(context, false)
        assertFalse(TestLog.read(context, at)[0].passed)
        TestLog.heard(context, true)
        assertTrue(TestLog.read(context, at)[0].passed)
        assertNull(TestLog.read(context, at)[1].heard) // the older test is untouched
    }

    @Test
    fun keepsTheLastFewNewestFirst() {
        repeat(8) { TestLog.passed(context, at + it * 60_000L, at + it * 60_000L, shown = true) }
        assertEquals((7 downTo 3).map { at + it * 60_000L }, TestLog.read(context, at).map { it.at })
        assertEquals(TestLog.KEPT, TestLog.read(context, at).size)
    }

    @Test
    fun damagedTextIsSkippedNotFatal() {
        prefs.edit().putString("log", "x,y;;$at,oops,true;$at").commit()
        val all = TestLog.read(context, at)
        assertEquals(2, all.size)
        assertTrue(all.none { it.passed })
    }

    @Test
    fun aLateTestIsOverdueUntilItIsGivenUp() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        TestLog.armed(c, 1_000_000)
        assertEquals(0L, TestLog.overdue(c, 999_999))
        assertEquals(1_000_000L, TestLog.overdue(c, 1_000_000 + TestLog.GIVE_UP_MS))
        assertEquals(0L, TestLog.overdue(c, 1_000_001 + TestLog.GIVE_UP_MS))
    }
}
