package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.ui.Wins
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The missions: which one an alarm uses, that damage always ends in sums, and the rules of shaking, memory and levels. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissionPickTest {
    private val c: Context = ApplicationProvider.getApplicationContext()

    @Before fun clean() {
        listOf("mission_pick", "wins", AlarmScheduler.PREFS).forEach { DeviceStorage.prefs(c, it).edit().clear().commit() }
        RingState.queued = 0
        RingState.ringing.value = false
    }

    private fun alarm(id: Long, mission: String = "shake", level: Int = 2, stillUp: Boolean = false) =
        Alarm(id = id, hour = 7, minute = 0, mission = mission, level = level, stillUp = stillUp)

    @Test
    fun armingAnAlarmRemembersItsMissionAlsoForItsSnooze() {
        AlarmScheduler(c).schedule(alarm(5))
        val want = MissionPick(MissionPick.Kind.SHAKE, MissionPick.HARD, stillUp = false)
        assertEquals(want, MissionPick.forRing(c, 5, Snooze.NONE))
        assertEquals(want, MissionPick.forRing(c, AlarmScheduler.snoozeId(5), Snooze(5, 3, 5, 1)))
        AlarmScheduler(c).cancel(5) // a one-time alarm is cancelled the moment it rings: its mission must stay
        assertEquals(want, MissionPick.forRing(c, 5, Snooze.NONE))
    }

    @Test
    fun anythingUnknownOrDamagedMeansTheNormalSums() {
        for (s in listOf(null, "", ",,", "photo,1,true", "math,x,true")) assertEquals("$s", MissionPick(), MissionPick.parse(s))
        assertEquals(MissionPick.HARD, MissionPick.parse("math,99,true").level)
        assertEquals(MissionPick(), MissionPick.forRing(c, AlarmScheduler.TEST_ID, Snooze.NONE))
        assertEquals(MissionPick(), MissionPick.forRing(c, AlarmScheduler.WAKE_ID, Snooze.NONE))
    }

    @Test
    fun stillUpIsAskedUnlessThisAlarmSaysNo() {
        fun solve(id: Long): Boolean {
            RingState.alarmId = id
            RingState.dueAt = 1_800_000_000_000L + id
            RingState.snooze = Snooze.NONE
            RingActions.solved(c)
            return DeviceStorage.prefs(c, AlarmScheduler.PREFS).contains("wake_check_at").also { AlarmScheduler(c).cancelWakeCheck() }
        }
        MissionPick.save(c, alarm(5, stillUp = false))
        MissionPick.save(c, alarm(6, stillUp = true))
        assertFalse(solve(5))
        assertTrue(solve(6))
        assertTrue("its own re-ring always asks again", solve(AlarmScheduler.WAKE_ID))
    }

    @Test
    fun theHomeScreenKnowsTheSnoozeGoingOn() {
        assertEquals(0L, AlarmScheduler.pendingSnooze(c))
        AlarmScheduler(c).schedule(alarm(5))
        assertEquals("an ordinary alarm is no snooze", 0L, AlarmScheduler.pendingSnooze(c))
        val at = AlarmScheduler(c).scheduleSnooze(Snooze(5, 3, 10, 0), "Gym", "s")
        assertEquals(at, AlarmScheduler.pendingSnooze(c))
        assertEquals(0L, AlarmScheduler.pendingSnooze(c, now = at + 1))
        assertTrue(shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms.isNotEmpty())
    }

    @Test
    fun levelsStaySolvableOnTheKeypad() {
        val r = Random(7)
        repeat(3_000) {
            for (level in 0..2) {
                val p = MathMission.next(r, level)
                assertTrue("$p", p.answer in 0..9_999)
                assertTrue(MathMission.isCorrect(p, "${p.answer}"))
            }
            assertTrue(MathMission.next(r, MissionPick.EASY).answer <= 20)
            assertEquals(MathMission.TIMES, MathMission.next(r, MissionPick.HARD).op)
        }
    }

    @Test
    fun onlyRealShakesCount() {
        val s = ShakeCounter()
        assertFalse("lying still", s.feed(0f, 0f, 9.81f, 1_000))
        assertFalse("walking", s.feed(0f, 4f, 13f, 1_300))
        assertTrue(s.feed(25f, 0f, 9.8f, 2_000))
        assertFalse("the same jolt", s.feed(25f, 0f, 9.8f, 2_050))
        assertTrue(s.feed(-25f, 0f, 9.8f, 2_300))
    }

    @Test
    fun memoryDealsDifferentTilesOnTheBoard() {
        val r = Random(3)
        for (level in 0..2) {
            repeat(200) {
                val t = MemoryMission.deal(level, r)
                assertEquals(3 + level, t.size)
                assertTrue(t.all { it in 0 until MemoryMission.SIDE * MemoryMission.SIDE })
            }
        }
    }

    @Test
    fun morningsAreCountedOncePerDayAndKeepTheBestRun() {
        val day = 86_400_000L
        val t = 1_800_000_000_000L
        for (d in 0..3) Wins.record(c, t + d * day, tookMs = 30_000)
        Wins.record(c, t + 3 * day + 60_000, tookMs = 99_000) // a second alarm that morning
        Wins.record(c, t + 9 * day, tookMs = 20_000)
        val w = Wins.read(c, t + 9 * day)
        assertEquals(listOf(1, 4, 5), listOf(w.streak, w.best, w.total))
        assertEquals(setOf(30, 20), w.days.values.toSet())
        repeat(90) { Wins.record(c, t + (10 + it) * day, tookMs = 1_000) }
        assertEquals(60, Wins.read(c, t + 99 * day).days.size)
    }

    @Test
    fun aSurpriseIsARealMissionAndStaysTheSameForOneRing() {
        val any = MissionPick(MissionPick.Kind.ANY, MissionPick.HARD)
        val seen = (0 until 200).map { any.settled("7:$it") }
        assertEquals(seen, (0 until 200).map { any.settled("7:$it") })
        assertEquals(MissionPick.Kind.entries.toSet() - MissionPick.Kind.ANY, seen.map { it.kind }.toSet())
        assertEquals(setOf(MissionPick.HARD), seen.map { it.level }.toSet())
        assertEquals(MissionPick(MissionPick.Kind.SHAKE), MissionPick(MissionPick.Kind.SHAKE).settled("1:1"))
    }
}
