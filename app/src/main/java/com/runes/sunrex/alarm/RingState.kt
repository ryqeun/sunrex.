package com.runes.sunrex.alarm

import kotlinx.coroutines.flow.MutableStateFlow

/** Shared between the ring service and the ring screen. */
object RingState {
    val ringing = MutableStateFlow(false)
    val label = MutableStateFlow("")
    var alarmId = 0L
}
