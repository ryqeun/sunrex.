package com.runes.sunrex

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.DeviceStorage
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.RingState
import com.runes.sunrex.alarm.StandbyService
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * CI-only adb hook (e2e and e2eRelease build types, never in the shipped APKs). Examples:
 *   am broadcast -n com.runes.sunrex/.E2eHooks -a com.runes.sunrex.e2e.ADD --ei inMinutes 2
 *   am broadcast -n com.runes.sunrex/.E2eHooks -a com.runes.sunrex.e2e.ADD --ei hour 7 --ei minute 10 --ei days 127 --ei snooze 1
 *   am broadcast -n com.runes.sunrex/.E2eHooks -a com.runes.sunrex.e2e.ADD --ei inMinutes 2 --es sound content://media/external/audio/media/999999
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
                            sound = i.getStringExtra("sound") ?: Alarm(hour = 0, minute = 0).sound, // CORE-33: a gone/unreadable ringtone URI
                            snoozeCount = i.getIntExtra("snooze", 0),
                            snoozeMinutes = i.getIntExtra("snoozeMin", 5)
                        )
                        val id = dao.upsert(a)
                        scheduler.schedule(a.copy(id = id))
                        EventLog.add(c, "e2e: added #$id at %02d:%02d days=${a.days}".format(hour, minute))
                    }

                    "com.runes.sunrex.e2e.DUMP_HEAP" -> {
                        E2eLeaks.dumpHeap()
                    }

                    // CORE-33 faults (see [fault])
                    "com.runes.sunrex.e2e.DELETE_CHANNEL", "com.runes.sunrex.e2e.SET_VOLUME", "com.runes.sunrex.e2e.CRASH_MAIN",
                    "com.runes.sunrex.e2e.SET_DND", "com.runes.sunrex.e2e.LOCK_DB" -> fault(c, i)

                    // Stops whatever rings without touching the alarms (soak: a ring caused by the test's own clock jump).
                    "com.runes.sunrex.e2e.STOP" -> stopRinging(c)

                    "com.runes.sunrex.e2e.CLEAR" -> {
                        dao.getAll().forEach {
                            scheduler.cancel(it.id)
                            scheduler.cancel(AlarmScheduler.snoozeId(it.id))
                            dao.delete(it)
                        }
                        scheduler.cancel(AlarmScheduler.TEST_ID)
                        DeviceStorage.prefs(c, "scheduler").edit().remove("test_at").commit() // or a clock change re-arms it
                        scheduler.cancelWakeCheck()
                        // Clean slate for the next scenario: stop anything still ringing, queued alarms included.
                        stopRinging(c)
                    }
                }
                // Not after LOCK_DB: the refresh would wait on the lock it just took, keep this broadcast open past
                // Android's 60 s receiver limit (an ANR) and hold up the alarm broadcast behind it (faults API 26,
                // run 47486884620: RING 43 s late, "Sunrex isn't responding" over the mission).
                if (i.action != "com.runes.sunrex.e2e.LOCK_DB") StandbyService.update(c)
            } finally {
                result.finish()
            }
        }
    }
}

/**
 * CORE-33 e2e faults: the ringing channel deleted (the next ring must re-create it); the alarm stream level where the
 * shell's volume commands don't work (API 34/37, run 47412592675); an uncaught exception on the main thread while the
 * mission is up (what a crash in the mission screen does).
 */
private fun fault(c: Context, i: Intent) {
    when (i.action) {
        "com.runes.sunrex.e2e.DELETE_CHANNEL" ->
            c.getSystemService(android.app.NotificationManager::class.java).deleteNotificationChannel(RingService.CHANNEL_ID)

        "com.runes.sunrex.e2e.SET_VOLUME" -> {
            val audio = c.getSystemService(android.media.AudioManager::class.java)
            val level = i.getIntExtra("level", 1)
            audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, level, 0)
            val now = audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
            EventLog.add(c, "e2e: alarm volume set to $level, reads $now")
        }

        "com.runes.sunrex.e2e.CRASH_MAIN" ->
            android.os.Handler(android.os.Looper.getMainLooper()).post { throw IllegalStateException("e2e: injected crash on the main thread") }

        // D1-5: Do Not Disturb where the shell can't set it (API 26: no `cmd notification set_dnd`, zen_mode ignored).
        // Needs notification policy access, which the e2e grants from the shell first. filter: 1 all, 2 priority, 3 none.
        "com.runes.sunrex.e2e.SET_DND" -> {
            val nm = c.getSystemService(android.app.NotificationManager::class.java)
            val want = i.getIntExtra("filter", android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
            if (nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(want)
            EventLog.add(c, "e2e: DND filter $want asked (policy access ${nm.isNotificationPolicyAccessGranted}), now ${nm.currentInterruptionFilter}")
        }

        // D1-5: the alarms database LOCKED (another connection holds an exclusive lock: every read and write by
        // Room gets SQLITE_BUSY) for `seconds`, as a stuck writer or a backup tool would.
        "com.runes.sunrex.e2e.LOCK_DB" -> {
            val seconds = i.getIntExtra("seconds", LOCK_DEFAULT_S)
            val ready = java.util.concurrent.CountDownLatch(1)
            Thread {
                val db = android.database.sqlite.SQLiteDatabase.openDatabase(
                    c.getDatabasePath("sunrex.db").path,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
                )
                try {
                    db.rawQuery("PRAGMA locking_mode=EXCLUSIVE", null).use { it.moveToFirst() }
                    db.beginTransaction()
                    db.execSQL("CREATE TABLE IF NOT EXISTS e2e_lock (x INTEGER)") // a write takes the exclusive lock
                    db.execSQL("INSERT INTO e2e_lock VALUES (1)")
                    EventLog.add(c, "e2e: database locked for $seconds s")
                    ready.countDown()
                    Thread.sleep(seconds * 1000L)
                } catch (e: android.database.sqlite.SQLiteException) {
                    EventLog.add(c, "e2e: database lock failed: $e")
                } finally {
                    ready.countDown()
                    if (db.inTransaction()) db.endTransaction() // rolled back: nothing of the test table stays
                    db.close()
                    EventLog.add(c, "e2e: database lock released")
                }
            }.start()
            ready.await(LOCK_WAIT_S, java.util.concurrent.TimeUnit.SECONDS)
        }
    }
}

/** Stops the ring, queued ones too (one stop rings the next alarm in line). */
private fun stopRinging(c: Context) {
    repeat(STOP_TRIES) {
        if (!RingState.ringing.value) return
        RingState.dismissing = true
        try {
            RingService.stop(c)
        } catch (_: Exception) {}
        Thread.sleep(STOP_WAIT_MS)
    }
}

private const val STOP_TRIES = 5
private const val STOP_WAIT_MS = 1_500L

private const val LOCK_DEFAULT_S = 120
private const val LOCK_WAIT_S = 10L
