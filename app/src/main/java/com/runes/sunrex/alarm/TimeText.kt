package com.runes.sunrex.alarm

import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Clock text that follows the phone's 12/24-hour setting. */
fun clockText(hour: Int, minute: Int, is24: Boolean): String =
    LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))

/** "Rings in 7 h 12 min" for a trigger [millis] from now (rounded up to the minute). */
fun ringsIn(millis: Long): String {
    val totalMin = ((millis + 59_999) / 60_000).coerceAtLeast(1)
    val d = totalMin / (24 * 60)
    val h = totalMin / 60 % 24
    val m = totalMin % 60
    return "Rings in " + listOfNotNull(
        "$d d".takeIf { d > 0 }, "$h h".takeIf { h > 0 }, "$m min".takeIf { m > 0 },
    ).joinToString(" ") + "."
}
