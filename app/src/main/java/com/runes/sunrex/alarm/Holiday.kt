package com.runes.sunrex.alarm

import com.runes.sunrex.data.Alarm
import java.time.LocalDate
import java.time.ZoneId

/** Holiday: every repeating alarm stays quiet for some days, then comes back by itself. One-time alarms still ring. */
object Holiday {
    val CHOICES = listOf(3, 7, 14)
    const val MAX_DAYS = 31L

    fun isOn(until: Long, now: Long) = until > now && until - now <= MAX_DAYS * 24 * 60 * 60 * 1000

    /** The first morning they ring again: [days] days from today, from midnight on. */
    fun until(days: Int, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = WallClock.zoned().toLocalDate()): Long =
        today.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()

    /** Until when the alarms are paused, or 0. */
    fun current(alarms: List<Alarm>, now: Long): Long =
        alarms.filter { it.enabled && it.repeats && isOn(it.pauseUntil, now) }.maxOfOrNull { it.pauseUntil } ?: 0L
}
