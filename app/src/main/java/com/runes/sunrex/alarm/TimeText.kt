package com.runes.sunrex.alarm

import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Clock text that follows the phone's 12/24-hour setting. */
fun clockText(hour: Int, minute: Int, is24: Boolean): String =
    LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))

/** "7 h 12 min" for [millis] from now (rounded up to the minute); units are passed in so they can be translated. */
fun durationText(
    millis: Long,
    days: (Long) -> String = { "$it d" },
    hours: (Long) -> String = { "$it h" },
    minutes: (Long) -> String = { "$it min" },
): String {
    val totalMin = ((millis + 59_999) / 60_000).coerceAtLeast(1)
    val d = totalMin / (24 * 60)
    val h = totalMin / 60 % 24
    val m = totalMin % 60
    return listOfNotNull(days(d).takeIf { d > 0 }, hours(h).takeIf { h > 0 }, minutes(m).takeIf { m > 0 }).joinToString(" ")
}
