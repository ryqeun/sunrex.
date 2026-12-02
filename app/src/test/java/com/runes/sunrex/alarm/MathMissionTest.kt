package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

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
}
