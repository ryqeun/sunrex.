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
    /** Snoozes allowed per wake-up: 0 (off, the default) to 3. */
    val snoozeCount: Int = 0,
    /** Snooze length in minutes: 5 or 10. */
    val snoozeMinutes: Int = 5,
    /** Trigger time (epoch ms) of the one upcoming ring the user chose to skip; 0 = none. */
    val skipAt: Long = 0,
) {
    val repeats: Boolean get() = days != 0
}
