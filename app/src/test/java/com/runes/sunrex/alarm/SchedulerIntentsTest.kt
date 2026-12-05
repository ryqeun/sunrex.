package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.R
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * D1-3 (CORE-43): scheduler behaviour that only fake kills covered before (log checks that passed on earlier tests'
 * lines): each alarm keeps its own ring and backup intents, a re-arm carries the new details, the missed-alarm
 * threshold (alarm time + backup + 1 min), and one-time alarms that rang before unlock are switched off once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchedulerIntentsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val log = LogSince(context) // only this test's lines (EventLog is process-wide)
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
    }

    @After fun close() = AppDatabase.reset()

    private fun armedIds() = am.scheduledAlarms.map { shadowOf(it.operation).savedIntent.getLongExtra(AlarmScheduler.EXTRA_ID, 0) }

    @Test
    fun everyAlarmKeepsItsOwnRingAndBackupIntents() {
        val s = AlarmScheduler(context)
        listOf(1L, 2L, 3L).forEach { s.schedule(Alarm(id = it, hour = 6 + it.toInt(), minute = 0, days = 127, label = "a$it")) }
        assertEquals("ring + backup for each of 3 alarms", 6, am.scheduledAlarms.size)
        assertEquals(6, am.scheduledAlarms.map { it.operation }.toSet().size)
        listOf(1L, 2L, 3L).forEach { assertTrue("arming #$it is logged", log.waitFor("scheduled #$it for ")) }
        assertEquals(listOf(1L, 1L, 2L, 2L, 3L, 3L), armedIds().sorted())
        s.cancel(2)
        assertEquals("cancelling #2 leaves the others armed", listOf(1L, 1L, 3L, 3L), armedIds().sorted())
    }

    @Test
    fun reArmingAnAlarmCarriesItsNewDetails() { // an edited label or sound must reach the ring
        val s = AlarmScheduler(context)
        s.schedule(Alarm(id = 5, hour = 7, minute = 0, days = 127, label = "old"))
        s.schedule(Alarm(id = 5, hour = 7, minute = 30, days = 127, label = "new", sound = "builtin:siren"))
        assertEquals(2, am.scheduledAlarms.size)
        am.scheduledAlarms.forEach {
            val i = shadowOf(it.operation).savedIntent
            assertEquals("new", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
            assertEquals("builtin:siren", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        }
    }

    @Test
    fun missedOnlyOnceTheBackupHadItsMinute() = runBlocking {
        // An alarm counts as missed only after its time + the 60 s backup ring + 1 min: before that it may still ring.
        val now = System.currentTimeMillis()
        prefs.edit().putLong("at_401", now - 2 * 60_000 + 5_000).putLong("at_402", now - 2 * 60_000 - 5_000).commit()
        AlarmScheduler(context).rescheduleAll(cause = "TIME_SET")
        assertFalse("still inside the backup window", log.has("MISSED #401"))
        assertTrue(log.lines().toString(), log.exactly("MISSED #402"))
        assertEquals(1, RingStats.totals(context)[RingStats.Kind.MISSED.ordinal])
        assertFalse("a reported alarm is forgotten", prefs.contains("at_402"))
        AlarmScheduler(context).rescheduleAll(cause = "TIME_SET")
        assertTrue("reported once, not on every re-arm", log.exactly("MISSED #402"))
    }

    @Test
    fun alarmMissedAcrossARebootSaysSo() = runBlocking {
        // The reason shown comes from Android's boot counter: same count = not rebooted.
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 5)
        val id = AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 7, minute = 0, days = 127, label = "boot"))
        AlarmScheduler(context).rescheduleAll() // armed during boot 5
        prefs.edit().putLong("at_$id", System.currentTimeMillis() - 10 * 60_000).commit()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 6)
        AlarmScheduler(context).rescheduleAll()
        val why = context.getString(R.string.why_rebooted)
        assertTrue(log.lines().toString(), log.waitFor("MISSED #$id at ") && log.lines().any { "MISSED #$id" in it && it.endsWith(why) })
        assertFalse("a reboot is no force-close", AlarmScheduler(context).wasKilled())
    }

    @Test
    fun oneTimeAlarmThatRangBeforeUnlockIsSwitchedOffOnce() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val id = dao.upsert(Alarm(hour = 6, minute = 0, days = 0, label = "once"))
        val keep = dao.upsert(Alarm(hour = 8, minute = 0, days = 0, label = "other"))
        prefs.edit().putBoolean("disable_$id", true).commit()
        AlarmScheduler(context).rescheduleAll()
        assertFalse("switched off", dao.get(id)!!.enabled)
        assertTrue("the other one-time alarm stays on", dao.get(keep)!!.enabled)
        assertFalse("the mark is gone", prefs.contains("disable_$id"))
        AlarmScheduler(context).rescheduleAll()
        assertTrue(log.lines().toString(), log.exactly("switched off one-time alarm $id that rang before unlock"))
    }
}
