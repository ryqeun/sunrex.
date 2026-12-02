package com.runes.sunrex.alarm

import kotlin.random.Random

/** Two-digit sums that a half-asleep brain can do, but not on autopilot. */
object MathMission {
    const val PROBLEMS = 3

    data class Problem(val a: Int, val b: Int, val plus: Boolean) {
        val answer get() = if (plus) a + b else a - b
        val text get() = "$a ${if (plus) "+" else "−"} $b"
    }

    /** What the keypad typed vs. the answer; anything that isn't the number is wrong. */
    fun isCorrect(problem: Problem, typed: String): Boolean = typed.toIntOrNull() == problem.answer

    fun next(random: Random = Random.Default): Problem {
        val plus = random.nextBoolean()
        val a = random.nextInt(10, 90)
        val b = random.nextInt(10, 90)
        // Subtraction keeps the bigger number first, so answers are never negative.
        return if (plus) Problem(a, b, true) else Problem(maxOf(a, b), minOf(a, b), false)
    }
}
