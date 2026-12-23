package com.runes.sunrex.data

import android.content.Context

/** What a new alarm starts with: sound, mission and snooze as the user set them once in Settings. Time and days are never remembered. */
object NewAlarm {
    private fun prefs(c: Context) = c.getSharedPreferences("new_alarm", Context.MODE_PRIVATE)

    fun of(c: Context, hour: Int = 7, minute: Int = 0): Alarm {
        val plain = Alarm(hour = hour, minute = minute)
        return try {
            val p = prefs(c)
            plain.copy(
                sound = p.getString("sound", null) ?: plain.sound,
                snoozeCount = p.getInt("snoozes", plain.snoozeCount).coerceIn(0, 3),
                snoozeMinutes = p.getInt("snooze_min", plain.snoozeMinutes),
                mission = p.getString("mission", null) ?: plain.mission,
                level = p.getInt("level", plain.level).coerceIn(0, 2),
                stillUp = p.getBoolean("still_up", plain.stillUp),
                vibrate = p.getBoolean("vibrate", plain.vibrate),
                gentle = p.getBoolean("gentle", plain.gentle)
            )
        } catch (_: RuntimeException) {
            plain // damaged settings never stop anyone from adding an alarm
        }
    }

    fun save(c: Context, a: Alarm) = prefs(c).edit()
        .putString("sound", a.sound)
        .putInt("snoozes", a.snoozeCount)
        .putInt("snooze_min", a.snoozeMinutes)
        .putString("mission", a.mission)
        .putInt("level", a.level)
        .putBoolean("still_up", a.stillUp)
        .putBoolean("vibrate", a.vibrate)
        .putBoolean("gentle", a.gentle)
        .apply()
}
