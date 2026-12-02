package com.runes.sunrex.alarm

import kotlin.random.Random

/** Two-digit sums that a half-asleep brain can do, but not on autopilot. */
object MathMission {
    const val PROBLEMS = 3
    private const val MIN_OPERAND = 10 // two digits
    private const val MAX_OPERAND_EXCLUSIVE = 90 // keeps sums under 180: hard to do on autopilot, easy awake

    data class Problem(val a: Int, val b: Int, val plus: Boolean) {
        val answer get() = if (plus) a + b else a - b
        val text get() = "$a ${if (plus) "+" else "−"} $b"
    }

    /** What the keypad typed vs. the answer; anything that isn't the number is wrong. */
    fun isCorrect(problem: Problem, typed: String): Boolean = typed.toIntOrNull() == problem.answer

    fun next(random: Random = Random.Default): Problem {
        val plus = random.nextBoolean()
        val a = random.nextInt(MIN_OPERAND, MAX_OPERAND_EXCLUSIVE)
        val b = random.nextInt(MIN_OPERAND, MAX_OPERAND_EXCLUSIVE)
        // Subtraction keeps the bigger number first, so answers are never negative.
        return if (plus) Problem(a, b, true) else Problem(maxOf(a, b), minOf(a, b), false)
    }
}
