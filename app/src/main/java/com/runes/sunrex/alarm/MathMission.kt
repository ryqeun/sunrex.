package com.runes.sunrex.alarm

import kotlin.random.Random

/** Two-digit sums that a half-asleep brain can do, but not on autopilot. */
object MathMission {
    const val PROBLEMS = 3
    private const val MIN_OPERAND = 10 // two digits
    private const val MAX_OPERAND_EXCLUSIVE = 90 // keeps sums under 180: hard to do on autopilot, easy awake

    private val TIMES_BIG = 12..20 // hard: 12-19 times 3-9, to be worked out, not remembered
    private val TIMES_SMALL = 3..10
    private const val EASY_MAX = 11 // easy: 2-10, sums up to 20

    /** [op]: '+', '−' or '×'. */
    data class Problem(val a: Int, val b: Int, val op: Char) {
        constructor(a: Int, b: Int, plus: Boolean) : this(a, b, if (plus) PLUS else MINUS)

        val plus get() = op == PLUS
        val answer
            get() = when (op) {
                PLUS -> a + b
                MINUS -> a - b
                else -> a * b
            }
        val text get() = "$a $op $b"
    }

    const val PLUS = '+'
    const val MINUS = '−'
    const val TIMES = '×'

    /** What the keypad typed vs. the answer; anything that isn't the number is wrong. */
    fun isCorrect(problem: Problem, typed: String): Boolean = typed.toIntOrNull() == problem.answer

    fun next(random: Random = Random.Default, level: Int = MissionPick.NORMAL): Problem {
        if (level ==
            MissionPick.HARD
        ) {
            return Problem(random.nextInt(TIMES_BIG.first, TIMES_BIG.last), random.nextInt(TIMES_SMALL.first, TIMES_SMALL.last), TIMES)
        }
        if (level == MissionPick.EASY) {
            val a = random.nextInt(2, EASY_MAX)
            val b = random.nextInt(2, EASY_MAX)
            return if (random.nextBoolean()) Problem(a, b, true) else Problem(a + b, b, false)
        }
        val plus = random.nextBoolean()
        val a = random.nextInt(MIN_OPERAND, MAX_OPERAND_EXCLUSIVE)
        val b = random.nextInt(MIN_OPERAND, MAX_OPERAND_EXCLUSIVE)
        // Subtraction keeps the bigger number first, so answers are never negative.
        return if (plus) Problem(a, b, true) else Problem(maxOf(a, b), minOf(a, b), false)
    }
}
