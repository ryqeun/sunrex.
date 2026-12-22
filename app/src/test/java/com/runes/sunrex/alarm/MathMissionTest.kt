package com.runes.sunrex.alarm

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathMissionTest {
    @Test
    fun problemsAreTwoDigitWithCorrectNonNegativeAnswers() {
        val random = Random(42)
        repeat(1000) {
            val p = MathMission.next(random)
            assertTrue(p.a in 10..89 && p.b in 10..89)
            assertEquals(if (p.plus) p.a + p.b else p.a - p.b, p.answer)
            assertTrue(p.answer >= 0)
        }
    }

    @Test
    fun sumTextIsWhatTheScreenAndTheE2eSolverRead() { // D1-3: "a + b" / "a − b" (U+2212), shown before "="
        assertEquals("12 + 34", MathMission.Problem(12, 34, true).text)
        assertEquals("50 − 7", MathMission.Problem(50, 7, false).text)
    }

    @Test
    fun plusOrMinusIsTheRandomDraw() { // CORE-20: a swapped if (plus) survived the test above
        repeat(200) { seed ->
            val p = MathMission.next(Random(seed))
            assertEquals("seed $seed", Random(seed).nextBoolean(), p.plus)
            if (!p.plus) assertTrue(p.a >= p.b)
        }
    }
}

class MathAnswerCheckTest {
    @Test
    fun onlyTheExactNumberIsCorrect() {
        val p = MathMission.Problem(45, 29, true)
        assertTrue(MathMission.isCorrect(p, "74"))
        assertTrue(MathMission.isCorrect(p, "074"))
        org.junit.Assert.assertFalse(MathMission.isCorrect(p, "75"))
        org.junit.Assert.assertFalse(MathMission.isCorrect(p, ""))
        org.junit.Assert.assertFalse(MathMission.isCorrect(MathMission.Problem(50, 20, false), "70"))
        assertTrue(MathMission.isCorrect(MathMission.Problem(50, 20, false), "30"))
    }

    @Test
    fun missionIsAlwaysThreeProblems() = assertEquals(3, MathMission.PROBLEMS)
}

class SnoozeEncodingTest {
    @Test
    fun snapshotRoundTrips() {
        val s = Snooze(42, 3, 10, 1)
        assertEquals(s, Snooze.parse(s.encode()))
        assertEquals(Snooze.NONE, Snooze.parse(null))
        assertEquals(Snooze.NONE, Snooze.parse("garbage"))
    }

    @Test
    fun theSumIsShownWithItsSign() { // read out by the screen reader too (L7)
        assertEquals("12 + 34", MathMission.Problem(12, 34, plus = true).text)
        assertEquals("56 − 21", MathMission.Problem(56, 21, plus = false).text)
    }
}
