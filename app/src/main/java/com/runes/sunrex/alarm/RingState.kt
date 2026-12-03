package com.runes.sunrex.alarm

import kotlinx.coroutines.flow.MutableStateFlow

/** Shared between the ring service and the ring screen. */
object RingState {
    val ringing = MutableStateFlow(false)
    val label = MutableStateFlow("")
    var alarmId = 0L
    var sound: String = ""
    var snooze: Snooze = Snooze.NONE

    /** When the current alarm was due (epoch ms), for the latency lines in the event log. */
    @Volatile var dueAt = 0L

    /** When the current ring started (epoch ms), for the screen check. */
    @Volatile var ringStartedAt = 0L

    /** Serial of the ring whose screen latency was already logged. */
    @Volatile var screenLoggedFor = -1

    /** Bumped for every new ring, so the mission screen starts fresh for a queued alarm. */
    val serial = MutableStateFlow(0)

    /** Alarms waiting behind the current ring. */
    @Volatile var queued = 0

    /** True while the ring/mission screen is on screen. */
    @Volatile var screenVisible = false

    /** Set just before the mission stops the alarm, so the watchdog doesn't pull the screen back. */
    @Volatile var dismissing = false
}
