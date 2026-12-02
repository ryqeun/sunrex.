package com.runes.sunrex

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.StandbyService
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import leakcanary.LeakCanary

/**
 * CI-only adb hook (e2e build type). Examples:
 *   am broadcast -n com.runes.sunrex/.E2eHooks -a com.runes.sunrex.e2e.ADD --ei inMinutes 2
 *   am broadcast -n com.runes.sunrex/.E2eHooks -a com.runes.sunrex.e2e.ADD --ei hour 7 --ei minute 10 --ei days 127 --ei snooze 1
 */
class E2eHooks : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(c).alarmDao()
                val scheduler = AlarmScheduler(c)
                when (i.action) {
                    "com.runes.sunrex.e2e.ADD" -> {
                        var hour = i.getIntExtra("hour", 7)
                        var minute = i.getIntExtra("minute", 0)
                        val inMinutes = i.getIntExtra("inMinutes", 0)
                        if (inMinutes > 0) {
                            // Next whole minute at least inMinutes away, so it can't be in the past.
                            val t = LocalDateTime.now().withSecond(0).withNano(0).plusMinutes(inMinutes.toLong())
                            hour = t.hour
                            minute = t.minute
                        }
                        val a = Alarm(
                            hour = hour,
                            minute = minute,
                            days = i.getIntExtra("days", 0),
                            label = i.getStringExtra("label") ?: "e2e",
                            snoozeCount = i.getIntExtra("snooze", 0),
                            snoozeMinutes = i.getIntExtra("snoozeMin", 5)
                        )
                        val id = dao.upsert(a)
                        scheduler.schedule(a.copy(id = id))
                        EventLog.add(c, "e2e: added #$id at %02d:%02d days=${a.days}".format(hour, minute))
                    }

                    "com.runes.sunrex.e2e.DUMP_HEAP" -> {
                        LeakCanary.config = LeakCanary.config.copy(dumpHeap = true)
                        LeakCanary.dumpHeap()
                    }

                    "com.runes.sunrex.e2e.CLEAR" -> {
                        dao.getAll().forEach {
                            scheduler.cancel(it.id)
                            scheduler.cancel(AlarmScheduler.snoozeId(it.id))
                            dao.delete(it)
                        }
                        scheduler.cancel(AlarmScheduler.TEST_ID)
                        scheduler.cancelWakeCheck()
                        // Clean slate for the next scenario: stop anything still ringing.
                        try {
                            RingService.stop(c)
                        } catch (_: Exception) {}
                    }
                }
                StandbyService.update(c)
            } finally {
                result.finish()
            }
        }
    }
}
