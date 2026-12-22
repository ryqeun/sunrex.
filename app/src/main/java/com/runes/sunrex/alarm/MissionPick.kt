package com.runes.sunrex.alarm

import android.content.Context
import com.runes.sunrex.data.Alarm

/**
 * Which mission stops an alarm, and how hard it is. Kept next to the database in storage the ring screen can read
 * before the first unlock. The alarm path never reads it: if it is missing or damaged, the mission is the normal sums,
 * so nothing here can keep an alarm from ringing or from being stopped.
 */
data class MissionPick(val kind: Kind = Kind.MATH, val level: Int = NORMAL, val stillUp: Boolean = true) {
    enum class Kind(val key: String) { MATH("math"), SHAKE("shake"), MEMORY("memory") }

    companion object {
        const val EASY = 0
        const val NORMAL = 1
        const val HARD = 2

        private fun prefs(c: Context) = DeviceStorage.prefs(c, "mission_pick")

        fun of(a: Alarm) = parse("${a.mission},${a.level},${a.stillUp}")

        fun save(c: Context, a: Alarm) = prefs(c).edit().putString("${a.id}", "${a.mission},${a.level},${a.stillUp}").apply()

        /** For the ring going on; a snoozed ring has its own id, but its [Snooze] still names the alarm. */
        fun forRing(c: Context, id: Long, snooze: Snooze): MissionPick = parse(prefs(c).getString("${if (snooze.alarmId > 0) snooze.alarmId else id}", null))

        internal fun parse(s: String?): MissionPick {
            val f = s.orEmpty().split(',')
            return MissionPick(
                Kind.entries.firstOrNull { it.key == f[0] } ?: Kind.MATH,
                f.getOrNull(1)?.toIntOrNull()?.coerceIn(EASY, HARD) ?: NORMAL,
                f.getOrNull(2) != "false"
            )
        }
    }
}
