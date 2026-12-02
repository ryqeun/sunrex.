package com.runes.sunrex.alarm

import android.content.Intent

/** Snooze rules for one wake-up, carried with the alarm intent. */
data class Snooze(val alarmId: Long, val max: Int, val minutes: Int, val used: Int) {
    val left get() = (max - used).coerceAtLeast(0)
    val isLast get() = left == 1

    fun putInto(i: Intent) {
        i.putExtra(K_ID, alarmId).putExtra(K_MAX, max).putExtra(K_MIN, minutes).putExtra(K_USED, used)
    }

    companion object {
        val NONE = Snooze(0, 0, 5, 0)
        private const val K_ID = "snooze_alarm"
        private const val K_MAX = "snooze_max"
        private const val K_MIN = "snooze_min"
        private const val K_USED = "snooze_used"

        fun from(i: Intent?): Snooze = if (i == null) NONE else Snooze(
            i.getLongExtra(K_ID, 0), i.getIntExtra(K_MAX, 0), i.getIntExtra(K_MIN, 5), i.getIntExtra(K_USED, 0),
        )
    }
}
