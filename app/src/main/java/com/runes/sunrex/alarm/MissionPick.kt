package com.runes.sunrex.alarm

import android.content.Context
import com.runes.sunrex.data.Alarm

/**
 * Which mission stops an alarm, and how hard it is. Kept next to the database in storage the ring screen can read
 * before the first unlock. The alarm path never reads it: if it is missing or damaged, the mission is the normal sums,
 * so nothing here can keep an alarm from ringing or from being stopped.
 */
data class MissionPick(
    val kind: Kind = Kind.MATH,
    val level: Int = NORMAL,
    val stillUp: Boolean = true,
    val vibrate: Boolean = true,
    val gentle: Boolean = false
) {
    enum class Kind(val key: String) { MATH("math"), SHAKE("shake"), MEMORY("memory"), TYPE("type"), ANY("any") }

    /** "Surprise me" becomes a real mission here: always the same one for the same ring, so a restarted screen can't swap it. */
    fun settled(ringKey: String): MissionPick = if (kind == Kind.ANY) copy(kind = REAL[ringKey.hashCode().mod(REAL.size)]) else this

    companion object {
        const val EASY = 0
        const val NORMAL = 1
        const val HARD = 2

        private val REAL = listOf(Kind.MATH, Kind.SHAKE, Kind.MEMORY, Kind.TYPE)

        private fun prefs(c: Context) = DeviceStorage.prefs(c, "mission_pick")

        private fun text(a: Alarm) = "${a.mission},${a.level},${a.stillUp},${a.vibrate},${a.gentle}"

        fun of(a: Alarm) = parse(text(a))

        fun save(c: Context, a: Alarm) = prefs(c).edit().putString("${a.id}", text(a)).apply()

        /** For the ring going on; a snoozed ring has its own id, but its [Snooze] still names the alarm. */
        fun forRing(c: Context, id: Long, snooze: Snooze): MissionPick = parse(prefs(c).getString("${if (snooze.alarmId > 0) snooze.alarmId else id}", null))

        internal fun parse(s: String?): MissionPick {
            val f = s.orEmpty().split(',')
            return MissionPick(
                Kind.entries.firstOrNull { it.key == f[0] } ?: Kind.MATH,
                f.getOrNull(1)?.toIntOrNull()?.coerceIn(EASY, HARD) ?: NORMAL,
                f.getOrNull(2) != "false",
                f.getOrNull(3) != "false",
                f.getOrNull(4) == "true"
            )
        }
    }
}
