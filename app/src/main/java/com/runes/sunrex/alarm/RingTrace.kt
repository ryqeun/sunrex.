package com.runes.sunrex.alarm

/**
 * What happened to each ring (alarm id + due time), for the ring lifecycle property test (L1). Nothing listens in
 * the app: [listener] is null there, and every call is a null check.
 */
object RingTrace {
    enum class Kind { RANG, RESUMED, MISSED, ENDED_UNSOLVED, SOLVED, SNOOZED, WAKE_CHECK_SHOWN }

    @Volatile internal var listener: ((Kind, Long, Long, Snooze) -> Unit)? = null

    fun note(kind: Kind, id: Long, at: Long, snooze: Snooze = Snooze.NONE) {
        listener?.invoke(kind, id, at, snooze)
    }
}
