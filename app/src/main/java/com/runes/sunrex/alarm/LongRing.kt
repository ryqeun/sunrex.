package com.runes.sunrex.alarm

/**
 * O1: what an unsolved ring does over time (owner's policy, 2026-12-03).
 * - Rings without a break for the first [CONTINUOUS_MS] (30 min), whatever happens.
 * - Then pauses, and re-rings [ON_MS] (5 min) in every [CYCLE_MS] (10 min): 30–35 pause, 35–40 ring, 40–45 pause…
 * - Ends unsolved [MAX_AFTER_ALARM_MS] (3 h) after the alarm time, or earlier if the battery is at [BATTERY_MIN_PERCENT]
 *   or below and not charging. Neither can end the first 30 min (a late or low-battery alarm still rings fully).
 * - The ring screen dims to minimum brightness after [DIM_AFTER_MS] (2 min) without a touch.
 */
object LongRing {
    const val CONTINUOUS_MS = 30 * 60_000L
    const val CYCLE_MS = 10 * 60_000L
    const val ON_MS = 5 * 60_000L
    const val MAX_AFTER_ALARM_MS = 3 * 60 * 60_000L
    const val DIM_AFTER_MS = 2 * 60_000L
    const val BATTERY_MIN_PERCENT = 5

    enum class Phase { RING, PAUSE, END_TIME, END_BATTERY }

    /** [sinceStart]: since this ring started; [sinceAlarm]: since the alarm time. */
    fun phase(sinceStart: Long, sinceAlarm: Long, batteryLow: Boolean): Phase = when {
        sinceStart < CONTINUOUS_MS -> Phase.RING
        sinceAlarm >= MAX_AFTER_ALARM_MS -> Phase.END_TIME
        batteryLow -> Phase.END_BATTERY
        (sinceStart - CONTINUOUS_MS) % CYCLE_MS < CYCLE_MS - ON_MS -> Phase.PAUSE
        else -> Phase.RING
    }

    /** Where the 30 minutes count from: the alarm time if this ring is (re)starting on time, else now. */
    fun origin(now: Long, alarmAt: Long, restarted: Boolean): Long = if (alarmAt in 1..now && (restarted || now - alarmAt < ON_TIME_MS)) alarmAt else now

    private const val ON_TIME_MS = 2 * 60_000L
}
