package com.runes.sunrex.alarm

import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val MINUTE_MS = 60_000L
private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59

/** Every day of the week, as the bits of an alarm's days. */
internal const val ALL_DAYS = 127

/** A damaged alarm row (a bad restore) can hold hour 99: it becomes the nearest real time instead of a crash on every start. */
fun safeTime(hour: Int, minute: Int): LocalTime = LocalTime.of(hour.coerceIn(0, LAST_HOUR), minute.coerceIn(0, LAST_MINUTE))

/** Clock text that follows the phone's 12/24-hour setting. */
fun clockText(hour: Int, minute: Int, is24: Boolean): String = safeTime(hour, minute).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))

/** "7 h 12 min" or "3 d 1 h" for [millis] from now (rounded up to the minute; days away, minutes are noise,
 * except just past a full day); units are passed in so they can be translated. */
fun durationText(millis: Long, days: (Long) -> String = { "$it d" }, hours: (Long) -> String = { "$it h" }, minutes: (Long) -> String = { "$it min" }): String {
    val totalMin = ((millis + MINUTE_MS - 1) / MINUTE_MS).coerceAtLeast(1) // round up to the minute
    val d = totalMin / (24 * 60)
    val h = totalMin / 60 % 24
    val m = totalMin % 60
    return listOfNotNull(
        days(d).takeIf {
            d > 0
        },
        hours(h).takeIf { h > 0 },
        minutes(m).takeIf { m > 0 && (d == 0L || (d == 1L && h == 0L)) }
    ).joinToString(" ")
}
