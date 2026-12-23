package com.runes.sunrex.ui

import android.content.Intent
import android.provider.AlarmClock
import com.runes.sunrex.data.Alarm
import java.util.Calendar

/**
 * An alarm asked for from outside ("Hey Google, set an alarm for 7", the icon's shortcut): only fills in the editor.
 * Any app can send this, so every value is checked, and nothing is saved until the user taps Save (EXTRA_SKIP_UI is ignored).
 * The rest is as in [start], what a new alarm begins with.
 */
internal fun askedAlarm(i: Intent?, start: Alarm = Alarm(hour = DEFAULT_HOUR, minute = 0)): Alarm? {
    if (i?.action != AlarmClock.ACTION_SET_ALARM) return null
    return try {
        val hour = i.getIntExtra(AlarmClock.EXTRA_HOUR, DEFAULT_HOUR).takeIf { it in 0..23 } ?: DEFAULT_HOUR
        val minute = i.getIntExtra(AlarmClock.EXTRA_MINUTES, 0).takeIf { it in 0..59 } ?: 0
        val days = i.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty().filterNotNull().filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
            .fold(0) { mask, d -> mask or (1 shl (d + 5) % 7) } // Calendar counts from Sunday = 1, Sunrex from Monday = bit 0
        start.copy(hour = hour, minute = minute, days = days, label = i.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().filter { it >= ' ' }.take(40))
    } catch (_: RuntimeException) {
        start // a broken request still opens a plain new alarm
    }
}

private const val DEFAULT_HOUR = 7
