package com.runes.sunrex.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** [days] is a bit mask: bit 0 = Monday … bit 6 = Sunday. 0 means ring once. */
@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val days: Int = 0,
    val label: String = "",
    val enabled: Boolean = true,
    /** A [com.runes.sunrex.alarm.Sounds] built-in id, or a phone ringtone URI. */
    val sound: String = "builtin:beeps",
) {
    val repeats: Boolean get() = days != 0
}
